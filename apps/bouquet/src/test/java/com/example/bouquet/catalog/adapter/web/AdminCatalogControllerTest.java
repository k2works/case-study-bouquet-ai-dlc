package com.example.bouquet.catalog.adapter.web;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.domain.model.DomainViolation;
import com.example.bouquet.catalog.domain.model.item.Item;
import com.example.bouquet.catalog.domain.model.item.ItemId;
import com.example.bouquet.catalog.domain.model.product.CompositionLine;
import com.example.bouquet.catalog.domain.model.product.Product;
import com.example.bouquet.catalog.domain.model.product.ProductId;
import com.example.bouquet.catalog.domain.model.supplier.Supplier;
import com.example.bouquet.catalog.domain.model.supplier.SupplierId;
import com.example.bouquet.PermitAllSecurityTestConfig;
import com.example.bouquet.account.adapter.security.AccountPrincipal;
import com.example.bouquet.account.domain.model.account.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 管理画面（単品・仕入先・商品）の Web 層テスト。業務ロジックは CatalogService のモックで置き換える。
 */
@WebMvcTest({AdminItemController.class, AdminSupplierController.class, AdminProductController.class})
@Import(PermitAllSecurityTestConfig.class)
class AdminCatalogControllerTest {

    @Autowired
    MockMvc mvc;
    @MockitoBean
    CatalogService service;

    private final Supplier supplier = new Supplier(new SupplierId(1L),
            new com.example.bouquet.catalog.domain.model.supplier.SupplierName("花市場"), null);
    private final Item rose = Item.register("バラ", 7, 10, 2, new SupplierId(1L)).withId(new ItemId(1L));

    @BeforeEach
    void setUp() {
        when(service.listSuppliers()).thenReturn(List.of(supplier));
        when(service.listItems()).thenReturn(List.of(rose));
        when(service.listProducts()).thenReturn(List.of());
    }

    // ---- 共通レイアウト ----

    private static org.springframework.test.web.servlet.request.RequestPostProcessor signedInAs(Role role) {
        AccountPrincipal principal = new AccountPrincipal(1L, "staff", role, true);
        return SecurityMockMvcRequestPostProcessors.authentication(UsernamePasswordAuthenticationToken.authenticated(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }

    @Test
    void 左サイドナビに単品_仕入先_商品の項目が出る() throws Exception {
        mvc.perform(get("/admin/items").with(signedInAs(Role.OWNER)))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/admin/items\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/admin/suppliers\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/admin/products\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/admin/purchase-orders\"")));
    }

    @Test
    void ナビの項目はロールで出し分ける_生花担当には発注を出さない() throws Exception {
        mvc.perform(get("/admin/items").with(signedInAs(Role.FLORIST)))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/admin/stock\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("href=\"/admin/purchase-orders\""))));
    }

    @Test
    void ナビにログイン中の利用者とログアウトを出す() throws Exception {
        mvc.perform(get("/admin/items").with(signedInAs(Role.OWNER)))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("action=\"/logout\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("staff")));
    }

    // ---- 単品 ----

    @Test
    void 単品一覧に登録済みの単品と仕入先名が表示される() throws Exception {
        mvc.perform(get("/admin/items"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("バラ")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("花市場")));
    }

    @Test
    void 単品登録の画面に仕入先の選択肢が出る() throws Exception {
        mvc.perform(get("/admin/items/new"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("花市場")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("必須")));
    }

    @Test
    void 単品を登録すると一覧へリダイレクトされる() throws Exception {
        when(service.registerItem(anyString(), anyInt(), anyInt(), anyInt(), anyLong())).thenReturn(rose);

        mvc.perform(post("/admin/items")
                        .param("name", "バラ").param("shelfLifeDays", "7").param("purchaseUnit", "10")
                        .param("leadTimeDays", "2").param("supplierId", "1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/items"));
        verify(service).registerItem("バラ", 7, 10, 2, 1L);
    }

    @Test
    void 必須項目が欠けると誤りを示し他の入力を保持する() throws Exception {
        mvc.perform(post("/admin/items")
                        .param("name", "").param("shelfLifeDays", "7").param("purchaseUnit", "10")
                        .param("leadTimeDays", "2").param("supplierId", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("単品名を入力してください")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("value=\"10\"")));
        verify(service, never()).registerItem(any(), anyInt(), anyInt(), anyInt(), any());
    }

    @Test
    void 仕入先が未選択なら誤りを示す() throws Exception {
        mvc.perform(post("/admin/items")
                        .param("name", "バラ").param("shelfLifeDays", "7").param("purchaseUnit", "10")
                        .param("leadTimeDays", "2").param("supplierId", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("仕入先を選択してください")));
        verify(service, never()).registerItem(any(), anyInt(), anyInt(), anyInt(), any());
    }

    @Test
    void 数量の項目が整数でなければ誤りを示す() throws Exception {
        for (String bad : List.of("abc", "1.5", "0", "-1")) {
            mvc.perform(post("/admin/items")
                            .param("name", "バラ").param("shelfLifeDays", "7").param("purchaseUnit", "10")
                            .param("leadTimeDays", bad).param("supplierId", "1"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(org.hamcrest.Matchers.containsString("リードタイムは 1 以上の整数にしてください")));
        }
        verify(service, never()).registerItem(any(), anyInt(), anyInt(), anyInt(), any());
    }

    @Test
    void 業務ルール違反は該当の項目に示される() throws Exception {
        when(service.registerItem(anyString(), anyInt(), anyInt(), anyInt(), anyLong()))
                .thenThrow(new DomainViolation("name", "同じ名前の単品がすでにあります"));

        mvc.perform(post("/admin/items")
                        .param("name", "バラ").param("shelfLifeDays", "7").param("purchaseUnit", "10")
                        .param("leadTimeDays", "2").param("supplierId", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("同じ名前の単品がすでにあります")));
    }

    @Test
    void 入力値はエスケープされて表示される() throws Exception {
        mvc.perform(post("/admin/items")
                        .param("name", "<script>alert(1)</script>").param("shelfLifeDays", "x")
                        .param("purchaseUnit", "10").param("leadTimeDays", "2").param("supplierId", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("<script>alert(1)</script>"))))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("&lt;script&gt;")));
    }

    // ---- 仕入先 ----

    @Test
    void 仕入先の一覧と登録フォームが表示される() throws Exception {
        mvc.perform(get("/admin/suppliers"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("花市場")));
    }

    @Test
    void 仕入先を登録すると一覧へリダイレクトされる() throws Exception {
        when(service.registerSupplier(anyString(), any())).thenReturn(supplier);

        mvc.perform(post("/admin/suppliers").param("name", "花市場").param("contact", "03-0000-0000"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/suppliers"));
        verify(service).registerSupplier("花市場", "03-0000-0000");
    }

    @Test
    void 仕入先名が空なら誤りを示す() throws Exception {
        when(service.registerSupplier(eq(""), any())).thenThrow(new DomainViolation("name", "仕入先名を入力してください"));

        mvc.perform(post("/admin/suppliers").param("name", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("仕入先名を入力してください")));
    }

    // ---- 商品 ----

    @Test
    void 商品登録の画面に構成の単品の選択肢が出る() throws Exception {
        mvc.perform(get("/admin/products/new"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("バラ")));
    }

    @Test
    void 商品を登録すると一覧へリダイレクトされる() throws Exception {
        Product saved = Product.register("バラの花束", 3000, List.of(new CompositionLine(new ItemId(1L), 5)))
                .withId(new ProductId(1L));
        when(service.registerProduct(anyString(), anyInt(), anyList())).thenReturn(saved);

        mvc.perform(post("/admin/products")
                        .param("name", "バラの花束").param("price", "3000")
                        .param("lines[0].itemId", "1").param("lines[0].quantity", "5")
                        .param("lines[1].itemId", "").param("lines[1].quantity", ""))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/products"));
        verify(service).registerProduct("バラの花束", 3000, List.of(new CompositionLine(new ItemId(1L), 5)));
    }

    @Test
    void 構成が空なら誤りを示し入力を保持する() throws Exception {
        when(service.registerProduct(anyString(), anyInt(), anyList()))
                .thenThrow(new DomainViolation("composition", "構成を 1 行以上指定してください"));

        mvc.perform(post("/admin/products")
                        .param("name", "空の花束").param("price", "1000")
                        .param("lines[0].itemId", "").param("lines[0].quantity", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("構成を 1 行以上指定してください")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("空の花束")));
    }

    @Test
    void 価格が整数でなければ誤りを示す() throws Exception {
        mvc.perform(post("/admin/products")
                        .param("name", "花束").param("price", "abc")
                        .param("lines[0].itemId", "1").param("lines[0].quantity", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("価格は 0 以上の整数にしてください")));
        verify(service, never()).registerProduct(any(), anyInt(), anyList());
    }

    @Test
    void 数量が整数でなければ誤りを示す() throws Exception {
        mvc.perform(post("/admin/products")
                        .param("name", "花束").param("price", "1000")
                        .param("lines[0].itemId", "1").param("lines[0].quantity", "x"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("数量は 1 以上の整数にしてください")));
        verify(service, never()).registerProduct(any(), anyInt(), anyList());
    }

    @Test
    void 構成の行を追加できる() throws Exception {
        mvc.perform(post("/admin/products").param("addLine", "")
                        .param("name", "花束").param("price", "1000")
                        .param("lines[0].itemId", "1").param("lines[0].quantity", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("lines[1].quantity")));
        verify(service, never()).registerProduct(any(), anyInt(), anyList());
    }

    @Test
    void 商品一覧に登録済みの商品が表示される() throws Exception {
        Product p = Product.register("バラの花束", 3000, List.of(new CompositionLine(new ItemId(1L), 5)))
                .withId(new ProductId(1L));
        when(service.listProducts()).thenReturn(List.of(p));

        mvc.perform(get("/admin/products"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("バラの花束")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("3000")));
    }
}
