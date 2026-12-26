package com.example.bouquet.catalog.adapter.web;

import com.example.bouquet.PermitAllSecurityTestConfig;
import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.domain.model.DomainViolation;
import com.example.bouquet.catalog.domain.model.item.Item;
import com.example.bouquet.catalog.domain.model.item.ItemId;
import com.example.bouquet.catalog.domain.model.product.CompositionLine;
import com.example.bouquet.catalog.domain.model.product.Product;
import com.example.bouquet.catalog.domain.model.product.ProductId;
import com.example.bouquet.catalog.domain.model.supplier.Supplier;
import com.example.bouquet.catalog.domain.model.supplier.SupplierId;
import com.example.bouquet.catalog.domain.model.supplier.SupplierName;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 単品・商品の更新画面（A-13）の Web 層テスト。結果は、描画された画面の内容まで確かめる（成功・誤り）。
 */
@WebMvcTest({AdminItemController.class, AdminProductController.class})
@Import(PermitAllSecurityTestConfig.class)
class AdminCatalogUpdateControllerTest {

    @Autowired
    MockMvc mvc;
    @MockitoBean
    CatalogService service;

    private final Supplier supplier = new Supplier(new SupplierId(1L), new SupplierName("花市場"), null);
    private final Item rose = Item.register("バラ", 7, 10, 2, new SupplierId(1L)).withId(new ItemId(3L));
    private final Product bouquet = Product.register("バラの花束", 3000, List.of(new CompositionLine(new ItemId(3L), 5)))
            .withId(new ProductId(4L));

    @BeforeEach
    void setUp() {
        when(service.listSuppliers()).thenReturn(List.of(supplier));
        when(service.listItems()).thenReturn(List.of(rose));
        when(service.listProducts()).thenReturn(List.of(bouquet));
        when(service.findItem(3L)).thenReturn(Optional.of(rose));
        when(service.findProduct(4L)).thenReturn(Optional.of(bouquet));
    }

    // ---- 単品 ----

    @Test
    void 単品の一覧に編集へのリンクが出る() throws Exception {
        mvc.perform(get("/admin/items"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/admin/items/3/edit\"")));
    }

    @Test
    void 単品の編集画面は現在の属性を入力済みで表示する() throws Exception {
        mvc.perform(get("/admin/items/3/edit"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("単品を更新する")))
                .andExpect(content().string(containsString("action=\"/admin/items/3\"")))
                .andExpect(content().string(containsString("value=\"バラ\"")))
                .andExpect(content().string(containsString("value=\"7\"")))
                .andExpect(content().string(containsString("value=\"10\"")))
                .andExpect(content().string(containsString("value=\"2\"")))
                .andExpect(content().string(containsString("<option value=\"1\" selected=\"selected\">花市場</option>")))
                .andExpect(content().string(containsString("更新後に入荷する在庫から")));
    }

    @Test
    void 登録されていない単品の編集画面は404() throws Exception {
        when(service.findItem(99L)).thenReturn(Optional.empty());

        mvc.perform(get("/admin/items/99/edit")).andExpect(status().isNotFound());
    }

    @Test
    void 単品を更新すると一覧へ戻り成功のメッセージが出る() throws Exception {
        when(service.updateItem(anyLong(), anyString(), anyInt(), anyInt(), anyInt(), anyLong())).thenReturn(rose);

        mvc.perform(post("/admin/items/3")
                        .param("name", "バラ").param("shelfLifeDays", "5").param("purchaseUnit", "20")
                        .param("leadTimeDays", "3").param("supplierId", "1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/items"))
                .andExpect(flash().attribute("message", "単品「バラ」を更新しました"));
        verify(service).updateItem(3L, "バラ", 5, 20, 3, 1L);

        // 遷移先の一覧に、メッセージが描画される
        mvc.perform(get("/admin/items").flashAttr("message", "単品「バラ」を更新しました"))
                .andExpect(content().string(containsString("単品「バラ」を更新しました")));
    }

    @Test
    void 入力の誤りは更新せず_誤りと入力を描画して編集画面に戻す() throws Exception {
        mvc.perform(post("/admin/items/3")
                        .param("name", "").param("shelfLifeDays", "0").param("purchaseUnit", "20")
                        .param("leadTimeDays", "3").param("supplierId", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("単品を更新する")))
                .andExpect(content().string(containsString("単品名を入力してください")))
                .andExpect(content().string(containsString("value=\"20\"")))
                .andExpect(content().string(containsString("action=\"/admin/items/3\"")));
        verify(service, never()).updateItem(anyLong(), any(), anyInt(), anyInt(), anyInt(), any());
    }

    @Test
    void 名前の重複など業務ルール違反は該当の項目に描画される() throws Exception {
        when(service.updateItem(anyLong(), anyString(), anyInt(), anyInt(), anyInt(), anyLong()))
                .thenThrow(new DomainViolation("name", "同じ名前の単品がすでにあります"));

        mvc.perform(post("/admin/items/3")
                        .param("name", "カスミソウ").param("shelfLifeDays", "5").param("purchaseUnit", "20")
                        .param("leadTimeDays", "3").param("supplierId", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("同じ名前の単品がすでにあります")))
                .andExpect(content().string(containsString("value=\"カスミソウ\"")));
    }

    @Test
    void 更新の対象が消えていたら全体の誤りとして描画される() throws Exception {
        when(service.updateItem(anyLong(), anyString(), anyInt(), anyInt(), anyInt(), anyLong()))
                .thenThrow(new DomainViolation("itemId", "登録されていない単品です"));

        mvc.perform(post("/admin/items/3")
                        .param("name", "バラ").param("shelfLifeDays", "5").param("purchaseUnit", "20")
                        .param("leadTimeDays", "3").param("supplierId", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("登録されていない単品です")));
    }

    @Test
    void 登録の画面は従来どおり登録として表示される() throws Exception {
        mvc.perform(get("/admin/items/new"))
                .andExpect(content().string(containsString("単品を登録する")))
                .andExpect(content().string(containsString("action=\"/admin/items\"")))
                .andExpect(content().string(not(containsString("更新後に入荷する在庫から"))));
    }

    // ---- 商品 ----

    @Test
    void 商品の一覧に編集へのリンクが出る() throws Exception {
        mvc.perform(get("/admin/products"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/admin/products/4/edit\"")));
    }

    @Test
    void 商品の編集画面は現在の名前_価格_構成を入力済みで表示する() throws Exception {
        mvc.perform(get("/admin/products/4/edit"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("商品を更新する")))
                .andExpect(content().string(containsString("action=\"/admin/products/4\"")))
                .andExpect(content().string(containsString("value=\"バラの花束\"")))
                .andExpect(content().string(containsString("value=\"3000\"")))
                .andExpect(content().string(containsString("<option value=\"3\" selected=\"selected\">バラ</option>")))
                .andExpect(content().string(containsString("value=\"5\"")))
                .andExpect(content().string(containsString("登録済みの受注には影響しません")));
    }

    @Test
    void 登録されていない商品の編集画面は404() throws Exception {
        when(service.findProduct(99L)).thenReturn(Optional.empty());

        mvc.perform(get("/admin/products/99/edit")).andExpect(status().isNotFound());
    }

    @Test
    void 商品を更新すると一覧へ戻り成功のメッセージが出る() throws Exception {
        when(service.updateProduct(anyLong(), anyString(), anyInt(), anyList())).thenReturn(bouquet);

        mvc.perform(post("/admin/products/4")
                        .param("name", "バラの花束").param("price", "4000")
                        .param("lines[0].itemId", "3").param("lines[0].quantity", "8"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/products"))
                .andExpect(flash().attribute("message", "商品「バラの花束」を更新しました"));
        verify(service).updateProduct(eq(4L), eq("バラの花束"), eq(4000),
                eq(List.of(new CompositionLine(new ItemId(3L), 8))));

        mvc.perform(get("/admin/products").flashAttr("message", "商品「バラの花束」を更新しました"))
                .andExpect(content().string(containsString("商品「バラの花束」を更新しました")));
    }

    @Test
    void 構成が空なら更新せず_誤りを描画して編集画面に戻す() throws Exception {
        when(service.updateProduct(anyLong(), anyString(), anyInt(), anyList()))
                .thenThrow(new DomainViolation("composition", "構成を 1 行以上指定してください"));

        mvc.perform(post("/admin/products/4")
                        .param("name", "バラの花束").param("price", "4000")
                        .param("lines[0].itemId", "").param("lines[0].quantity", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("商品を更新する")))
                .andExpect(content().string(containsString("構成を 1 行以上指定してください")))
                .andExpect(content().string(containsString("value=\"4000\"")));
    }

    @Test
    void 価格が整数でなければ更新せず誤りを描画する() throws Exception {
        mvc.perform(post("/admin/products/4")
                        .param("name", "バラの花束").param("price", "abc")
                        .param("lines[0].itemId", "3").param("lines[0].quantity", "8"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("価格")));
        verify(service, never()).updateProduct(anyLong(), any(), anyInt(), anyList());
    }

    @Test
    void 構成の行を追加しても入力を保持し_更新の画面のままである() throws Exception {
        mvc.perform(post("/admin/products/4")
                        .param("addLine", "")
                        .param("name", "バラの花束").param("price", "4000")
                        .param("lines[0].itemId", "3").param("lines[0].quantity", "8"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("商品を更新する")))
                .andExpect(content().string(containsString("value=\"4000\"")))
                .andExpect(content().string(containsString("name=\"lines[1].itemId\"")));
        verify(service, never()).updateProduct(anyLong(), any(), anyInt(), anyList());
    }
}
