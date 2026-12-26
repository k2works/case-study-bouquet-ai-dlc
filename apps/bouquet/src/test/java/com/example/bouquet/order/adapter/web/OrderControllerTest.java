package com.example.bouquet.order.adapter.web;

import com.example.bouquet.PermitAllSecurityTestConfig;
import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.application.CatalogService.ProductInfo;
import com.example.bouquet.catalog.application.CatalogService.ProductLine;
import com.example.bouquet.customer.application.CustomerService;
import com.example.bouquet.order.application.OrderService;
import com.example.bouquet.order.application.OrderService.LineView;
import com.example.bouquet.order.application.OrderService.OrderView;
import com.example.bouquet.order.application.OrderService.OrderViolation;
import com.example.bouquet.order.application.OrderService.PlaceCommand;
import com.example.bouquet.order.application.OrderService.PlaceResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 注文の画面（得意先・スタッフ）の Web 層テスト。業務ロジックは各 Service のモックで置き換える。 */
@WebMvcTest({ShopController.class, AdminOrderController.class})
@Import(PermitAllSecurityTestConfig.class)
class OrderControllerTest {

    @Autowired
    MockMvc mvc;
    @MockitoBean
    OrderService orders;
    @MockitoBean
    CatalogService catalog;
    @MockitoBean
    CustomerService customers;

    private static OrderView view(long id, long customerId, LocalDate delivery) {
        return new OrderView(id, customerId, "花子", 10L, "バラの花束", 5000, delivery, delivery.minusDays(1),
                "山田花子", "東京都千代田区 1-1", "03-0000-0000", "おめでとう", "受注済", 0,
                LocalDateTime.of(2026, 6, 1, 10, 0), List.of(new LineView(1L, "バラ", 3)));
    }

    @BeforeEach
    void setUp() {
        when(catalog.listProductInfos()).thenReturn(List.of(new ProductInfo(10L, "バラの花束", 5000,
                List.of(new ProductLine(1L, 3)))));
        when(catalog.findProductInfo(10L)).thenReturn(Optional.of(new ProductInfo(10L, "バラの花束", 5000,
                List.of(new ProductLine(1L, 3)))));
        when(catalog.findProductInfo(999L)).thenReturn(Optional.empty());
        when(customers.findCustomerId("hana")).thenReturn(Optional.of(5L));
        when(customers.findCustomerId("michi")).thenReturn(Optional.of(6L));
    }

    // ---- 得意先 ----

    @Test
    void 商品の一覧に名前と価格と注文への導線を示す() throws Exception {
        mvc.perform(get("/shop/products").with(user("hana")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("バラの花束")))
                .andExpect(content().string(containsString("5,000 円")))
                .andExpect(content().string(containsString("/shop/products/10/order")));
    }

    @Test
    void 注文の画面は商品と注文キーを持ち_届け先の入力欄を出す() throws Exception {
        mvc.perform(get("/shop/products/10/order").with(user("hana")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("バラの花束")))
                .andExpect(content().string(containsString("name=\"orderKey\"")))
                .andExpect(content().string(containsString("name=\"destinationAddress\"")))
                .andExpect(content().string(containsString("type=\"date\"")));
    }

    @Test
    void 登録されていない商品の注文の画面は見つからない() throws Exception {
        mvc.perform(get("/shop/products/999/order").with(user("hana"))).andExpect(status().isNotFound());
    }

    @Test
    void 注文が受け付けられると_詳細へ移り_確認のメッセージを示す() throws Exception {
        when(orders.place(any())).thenReturn(new PlaceResult.Placed(7L, false));

        mvc.perform(post("/shop/orders").with(user("hana")).param("orderKey", "key-1").param("productId", "10")
                        .param("deliveryDate", "2026-06-10").param("destinationName", "山田花子")
                        .param("destinationAddress", "東京都千代田区 1-1").param("destinationPhone", "03-0000-0000")
                        .param("message", "おめでとう"))
                .andExpect(redirectedUrl("/shop/orders/7"))
                .andExpect(flash().attribute("message", "ご注文を受け付けました"));

        ArgumentCaptor<PlaceCommand> captor = ArgumentCaptor.forClass(PlaceCommand.class);
        verify(orders).place(captor.capture());
        assertThat(captor.getValue().customerId()).as("得意先は、認証されたログイン ID から決まる").isEqualTo(5L);
        assertThat(captor.getValue().deliveryDate()).isEqualTo(LocalDate.of(2026, 6, 10));
        assertThat(captor.getValue().orderKey()).isEqualTo("key-1");
    }

    @Test
    void 二重に確定された注文は_すでに受け付けていることを示す() throws Exception {
        when(orders.place(any())).thenReturn(new PlaceResult.Placed(7L, true));

        mvc.perform(post("/shop/orders").with(user("hana")).param("orderKey", "key-1").param("productId", "10")
                        .param("deliveryDate", "2026-06-10").param("destinationName", "a")
                        .param("destinationAddress", "b").param("destinationPhone", "c"))
                .andExpect(redirectedUrl("/shop/orders/7"))
                .andExpect(flash().attribute("message", "この注文は、すでに受け付けています"));
    }

    @Test
    void 在庫が足りず受け付けられなければ_足りない単品と日付を示し_入力を保持する() throws Exception {
        when(orders.place(any())).thenReturn(new PlaceResult.Rejected("バラ", LocalDate.of(2026, 6, 9)));

        mvc.perform(post("/shop/orders").with(user("hana")).param("orderKey", "key-1").param("productId", "10")
                        .param("deliveryDate", "2026-06-10").param("destinationName", "山田花子")
                        .param("destinationAddress", "東京都千代田区 1-1").param("destinationPhone", "03"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("「バラ」の在庫が 2026-06-09 に足りない")))
                .andExpect(content().string(containsString("山田花子")))
                .andExpect(content().string(containsString("value=\"key-1\"")));
    }

    @Test
    void 届け先の不備は該当の項目に示し_入力を保持する() throws Exception {
        when(orders.place(any())).thenThrow(new OrderViolation("destinationAddress", "届け先の住所を入力してください"));

        mvc.perform(post("/shop/orders").with(user("hana")).param("orderKey", "key-1").param("productId", "10")
                        .param("deliveryDate", "2026-06-10").param("destinationName", "山田花子")
                        .param("destinationAddress", "").param("destinationPhone", "03"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("届け先の住所を入力してください")))
                .andExpect(content().string(containsString("山田花子")));
    }

    @Test
    void 届け日が日付でなければ_誤りを示し_注文しない() throws Exception {
        mvc.perform(post("/shop/orders").with(user("hana")).param("orderKey", "key-1").param("productId", "10")
                        .param("deliveryDate", "あした"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("届け日は日付（年-月-日）で入力してください")));
        verify(orders, never()).place(any());
    }

    @Test
    void 入力値はエスケープされて表示される() throws Exception {
        when(orders.place(any())).thenThrow(new OrderViolation("destinationAddress", "誤り"));

        mvc.perform(post("/shop/orders").with(user("hana")).param("orderKey", "key-1").param("productId", "10")
                        .param("deliveryDate", "2026-06-10").param("destinationName", "<script>alert(1)</script>")
                        .param("destinationAddress", "x").param("destinationPhone", "03"))
                .andExpect(content().string(not(containsString("<script>alert(1)</script>"))))
                .andExpect(content().string(containsString("&lt;script&gt;")));
    }

    @Test
    void 得意先でないログイン_ID_は拒否する() throws Exception {
        mvc.perform(get("/shop/orders").with(user("staff"))).andExpect(status().isForbidden());
    }

    @Test
    void 自分の注文の一覧と詳細を見られる() throws Exception {
        when(orders.listByCustomer(5L)).thenReturn(List.of(view(7L, 5L, LocalDate.of(2026, 6, 10))));
        when(orders.findForCustomer(5L, 7L)).thenReturn(Optional.of(view(7L, 5L, LocalDate.of(2026, 6, 10))));

        mvc.perform(get("/shop/orders").with(user("hana")))
                .andExpect(content().string(containsString("2026-06-10")))
                .andExpect(content().string(containsString("/shop/orders/7")));
        mvc.perform(get("/shop/orders/7").with(user("hana")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("山田花子")))
                .andExpect(content().string(containsString("バラ 3 本")))
                .andExpect(content().string(containsString("出荷日")))
                .andExpect(content().string(containsString("2026-06-09")));
    }

    @Test
    void 他人の注文の詳細は見つからない() throws Exception {
        when(orders.findForCustomer(5L, 8L)).thenReturn(Optional.empty());

        mvc.perform(get("/shop/orders/8").with(user("hana"))).andExpect(status().isNotFound());
    }

    @Test
    void 注文がなければ_その旨を示す() throws Exception {
        when(orders.listByCustomer(anyLong())).thenReturn(List.of());

        mvc.perform(get("/shop/orders").with(user("hana")))
                .andExpect(content().string(containsString("ご注文はまだありません")));
    }

    // ---- スタッフ ----

    @Test
    void 受注の一覧は届け日と出荷日と得意先を示す() throws Exception {
        when(orders.search(any())).thenReturn(List.of(view(7L, 5L, LocalDate.of(2026, 6, 10))));

        mvc.perform(get("/admin/orders").with(user("staff")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("2026-06-10")))
                .andExpect(content().string(containsString("2026-06-09")))
                .andExpect(content().string(containsString("花子")))
                .andExpect(content().string(containsString("/admin/orders/new")));
    }

    @Test
    void 受注がなければ_該当なしと示す() throws Exception {
        when(orders.search(any())).thenReturn(List.of());

        mvc.perform(get("/admin/orders").with(user("staff")))
                .andExpect(content().string(containsString("該当する受注はありません")));
    }

    @Test
    void 電話注文は_指定した得意先として受け付ける() throws Exception {
        when(orders.place(any())).thenReturn(new PlaceResult.Placed(9L, false));

        mvc.perform(post("/admin/orders").with(user("staff")).param("orderKey", "key-2")
                        .param("customerLoginId", "michi").param("productId", "10")
                        .param("deliveryDate", "2026-06-10").param("destinationName", "山田花子")
                        .param("destinationAddress", "東京都千代田区 1-1").param("destinationPhone", "03"))
                .andExpect(redirectedUrl("/admin/orders/9"))
                .andExpect(flash().attribute("message", "電話注文を登録しました"));

        ArgumentCaptor<PlaceCommand> captor = ArgumentCaptor.forClass(PlaceCommand.class);
        verify(orders).place(captor.capture());
        assertThat(captor.getValue().customerId()).isEqualTo(6L);
    }

    @Test
    void 電話注文の得意先が見つからなければ_誤りを示し_注文しない() throws Exception {
        when(customers.findCustomerId("nobody")).thenReturn(Optional.empty());

        mvc.perform(post("/admin/orders").with(user("staff")).param("orderKey", "key-2")
                        .param("customerLoginId", "nobody").param("productId", "10")
                        .param("deliveryDate", "2026-06-10"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("得意先が見つかりません")));
        verify(orders, never()).place(any());
    }

    @Test
    void 存在しない受注の詳細は見つからない() throws Exception {
        when(orders.findById(99L)).thenReturn(Optional.empty());

        mvc.perform(get("/admin/orders/99").with(user("staff"))).andExpect(status().isNotFound());
    }

    @Test
    void 電話注文の画面は商品の選択肢と得意先の入力欄を出す() throws Exception {
        mvc.perform(get("/admin/orders/new").with(user("staff")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"customerLoginId\"")))
                .andExpect(content().string(containsString("バラの花束（5,000 円）")));
    }
}
