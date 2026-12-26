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
import static org.mockito.ArgumentMatchers.anyString;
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
@Import({PermitAllSecurityTestConfig.class, OrderControllerTest.FixedClockConfig.class})
class OrderControllerTest {

    /** 「本日」を固定する（受注一覧の「本日出荷」「明日出荷」のリンクの日付を確かめるため）。 */
    @org.springframework.boot.test.context.TestConfiguration
    static class FixedClockConfig {
        @org.springframework.context.annotation.Bean
        java.time.Clock clock() {
            return java.time.Clock.fixed(java.time.Instant.parse("2026-06-01T01:00:00Z"),
                    java.time.ZoneId.of("Asia/Tokyo"));
        }
    }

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
    void 変更できる受注には_届け日を変更するリンクを出し_出荷済や3回変更済には出さない() throws Exception {
        OrderView ordered = view(7L, 5L, LocalDate.of(2026, 6, 10));
        OrderView shipped = new OrderView(8L, 5L, "花子", 10L, "バラの花束", 5000, LocalDate.of(2026, 6, 10),
                LocalDate.of(2026, 6, 9), "山田花子", "東京都千代田区 1-1", "03-0000-0000", null, "出荷済", 0,
                LocalDateTime.of(2026, 6, 1, 10, 0), List.of(new LineView(1L, "バラ", 3)));
        OrderView maxed = new OrderView(9L, 5L, "花子", 10L, "バラの花束", 5000, LocalDate.of(2026, 6, 10),
                LocalDate.of(2026, 6, 9), "山田花子", "東京都千代田区 1-1", "03-0000-0000", null, "受注済", 3,
                LocalDateTime.of(2026, 6, 1, 10, 0), List.of(new LineView(1L, "バラ", 3)));
        when(orders.listByCustomer(5L)).thenReturn(List.of(ordered, shipped, maxed));
        when(orders.findForCustomer(5L, 7L)).thenReturn(Optional.of(ordered));
        when(orders.findForCustomer(5L, 8L)).thenReturn(Optional.of(shipped));
        when(orders.findForCustomer(5L, 9L)).thenReturn(Optional.of(maxed));

        mvc.perform(get("/shop/orders").with(user("hana")))
                .andExpect(content().string(containsString("/shop/orders/7/date-change")))
                .andExpect(content().string(not(containsString("/shop/orders/8/date-change"))))
                .andExpect(content().string(not(containsString("/shop/orders/9/date-change"))));
        mvc.perform(get("/shop/orders/7").with(user("hana")))
                .andExpect(content().string(containsString("/shop/orders/7/date-change")));
        mvc.perform(get("/shop/orders/8").with(user("hana")))
                .andExpect(content().string(not(containsString("/date-change"))));
        mvc.perform(get("/shop/orders/9").with(user("hana")))
                .andExpect(content().string(not(containsString("/date-change"))));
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
        when(customers.detail(6L)).thenReturn(Optional.of(new CustomerService.CustomerDetail(
                new CustomerService.CustomerSummary(6L, "美智", "090-0000-0000", false), List.of())));
        when(orders.place(any())).thenReturn(new PlaceResult.Placed(9L, false));

        mvc.perform(post("/admin/orders").with(user("staff")).param("orderKey", "key-2")
                        .param("customerId", "6").param("productId", "10")
                        .param("deliveryDate", "2026-06-10").param("destinationName", "山田花子")
                        .param("destinationAddress", "東京都千代田区 1-1").param("destinationPhone", "03"))
                .andExpect(redirectedUrl("/admin/orders/9"))
                .andExpect(flash().attribute("message", "電話注文を登録しました"));

        ArgumentCaptor<PlaceCommand> captor = ArgumentCaptor.forClass(PlaceCommand.class);
        verify(orders).place(captor.capture());
        assertThat(captor.getValue().customerId()).isEqualTo(6L);
    }

    @Test
    void 電話注文の得意先が選ばれていなければ_誤りを示し_注文しない() throws Exception {
        for (String customerId : new String[]{"", "abc", "999"}) {
            mvc.perform(post("/admin/orders").with(user("staff")).param("orderKey", "key-2")
                            .param("customerId", customerId).param("productId", "10")
                            .param("deliveryDate", "2026-06-10"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("得意先を選んでください")));
        }
        verify(orders, never()).place(any());
    }

    @Test
    void 存在しない受注の詳細は見つからない() throws Exception {
        when(orders.findById(99L)).thenReturn(Optional.empty());

        mvc.perform(get("/admin/orders/99").with(user("staff"))).andExpect(status().isNotFound());
    }

    @Test
    void 電話注文の画面は_得意先を選ぶ前は検索と登録を出し_注文の入力は出さない() throws Exception {
        mvc.perform(get("/admin/orders/new").with(user("staff")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"q\"")))
                .andExpect(content().string(containsString("name=\"name\"")))
                .andExpect(content().string(containsString("name=\"contact\"")))
                .andExpect(content().string(not(containsString("name=\"productId\""))))
                .andExpect(content().string(not(containsString("customerLoginId"))));
    }

    // ---- 電話注文: 得意先を検索して選ぶ・登録する（H8） ----

    private static CustomerService.CustomerSummary sato() {
        return new CustomerService.CustomerSummary(7L, "佐藤花子", "090-1234-5678", false);
    }

    @Test
    void 検索すると_一致した得意先が一覧され_選ぶリンクがある() throws Exception {
        when(customers.search("佐藤")).thenReturn(List.of(sato()));

        mvc.perform(get("/admin/orders/new").with(user("staff")).param("q", "佐藤"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("佐藤花子")))
                .andExpect(content().string(containsString("090-1234-5678")))
                .andExpect(content().string(containsString("/admin/orders/new?customerId=7")))
                .andExpect(content().string(not(containsString("該当する得意先はありません"))));
    }

    @Test
    void 一致する得意先がなければ_該当なしと示す() throws Exception {
        when(customers.search("山本")).thenReturn(List.of());

        mvc.perform(get("/admin/orders/new").with(user("staff")).param("q", "山本"))
                .andExpect(content().string(containsString("該当する得意先はありません")));
    }

    @Test
    void 得意先を選ぶと_注文の入力が開き_得意先の氏名と過去の届け先を出す() throws Exception {
        when(customers.detail(7L)).thenReturn(Optional.of(new CustomerService.CustomerDetail(sato(),
                List.of(new CustomerService.DestinationView(3L, "山田花子", "東京都千代田区 1-1", "03-0000-0000")))));

        mvc.perform(get("/admin/orders/new").with(user("staff")).param("customerId", "7"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"customerId\"")))
                .andExpect(content().string(containsString("value=\"7\"")))
                .andExpect(content().string(containsString("佐藤花子")))
                .andExpect(content().string(containsString("name=\"productId\"")))
                .andExpect(content().string(containsString("山田花子")))
                // 入力済みの値を持ったまま選べるよう、リンクではなく、フォームの送信ボタン（GET）にする
                .andExpect(content().string(containsString("formaction=\"/admin/orders/new\"")))
                .andExpect(content().string(containsString("name=\"destinationId\"")));
    }

    @Test
    void 届け先を選んでも_入力済みの商品_届け日_メッセージは消えない() throws Exception {
        when(customers.detail(7L)).thenReturn(Optional.of(new CustomerService.CustomerDetail(sato(),
                List.of(new CustomerService.DestinationView(3L, "山田花子", "東京都千代田区 1-1", "03-0000-0000")))));
        when(customers.findDestination(7L, 3L)).thenReturn(Optional.of(
                new CustomerService.DestinationView(3L, "山田花子", "東京都千代田区 1-1", "03-0000-0000")));

        mvc.perform(get("/admin/orders/new").with(user("staff")).param("customerId", "7")
                        .param("orderKey", "key-1").param("productId", "10").param("deliveryDate", "2027-01-10")
                        .param("message", "お誕生日おめでとう").param("destinationId", "3"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"10\" selected=\"selected\"")))
                .andExpect(content().string(containsString("value=\"2027-01-10\"")))
                .andExpect(content().string(containsString("お誕生日おめでとう")))
                .andExpect(content().string(containsString("value=\"key-1\"")))
                .andExpect(content().string(containsString("value=\"山田花子\"")));
    }

    @Test
    void 届け先を選ぶと_その内容が入力済みになる() throws Exception {
        when(customers.detail(7L)).thenReturn(Optional.of(new CustomerService.CustomerDetail(sato(),
                List.of(new CustomerService.DestinationView(3L, "山田花子", "東京都千代田区 1-1", "03-0000-0000")))));
        when(customers.findDestination(7L, 3L)).thenReturn(Optional.of(
                new CustomerService.DestinationView(3L, "山田花子", "東京都千代田区 1-1", "03-0000-0000")));

        mvc.perform(get("/admin/orders/new").with(user("staff")).param("customerId", "7").param("destinationId", "3"))
                .andExpect(content().string(containsString("value=\"山田花子\"")))
                .andExpect(content().string(containsString("value=\"東京都千代田区 1-1\"")))
                .andExpect(content().string(containsString("value=\"03-0000-0000\"")));
    }

    @Test
    void 届け先がまだなければ_コピーできる届け先がないと示す() throws Exception {
        when(customers.detail(7L)).thenReturn(Optional.of(new CustomerService.CustomerDetail(sato(), List.of())));

        mvc.perform(get("/admin/orders/new").with(user("staff")).param("customerId", "7"))
                .andExpect(content().string(containsString("保存された届け先はまだありません")));
    }

    @Test
    void 存在しない得意先は選べない() throws Exception {
        when(customers.detail(99L)).thenReturn(Optional.empty());

        mvc.perform(get("/admin/orders/new").with(user("staff")).param("customerId", "99"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/admin/orders/new").with(user("staff")).param("customerId", "abc"))
                .andExpect(status().isNotFound());
    }

    @Test
    void 電話の客を登録すると_その得意先で注文の入力へ進む() throws Exception {
        when(customers.registerPhoneCustomer("鈴木一郎", "080-1111-2222")).thenReturn(8L);

        mvc.perform(post("/admin/orders/customers").with(user("staff")).param("name", "鈴木一郎")
                        .param("contact", "080-1111-2222"))
                .andExpect(redirectedUrl("/admin/orders/new?customerId=8"))
                .andExpect(flash().attribute("message", "電話の客を登録しました。注文を入力してください"));
    }

    @Test
    void 受注一覧には_本日出荷と明日出荷の定型リンクがある() throws Exception {
        when(orders.search(org.mockito.ArgumentMatchers.any())).thenReturn(List.of());

        mvc.perform(get("/admin/orders").with(user("staff")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("本日出荷")))
                .andExpect(content().string(containsString("shipFrom=2026-06-01&amp;shipTo=2026-06-01")))
                .andExpect(content().string(containsString("明日出荷")))
                .andExpect(content().string(containsString("shipFrom=2026-06-02&amp;shipTo=2026-06-02")));
    }

    @Test
    void 同じ連絡先の得意先がいれば_登録せずに知らせ_その得意先で注文できる() throws Exception {
        when(customers.findSameContact("080-1111-2222")).thenReturn(List.of(
                new CustomerService.CustomerSummary(4L, "鈴木一郎", "080-1111-2222", false)));

        mvc.perform(post("/admin/orders/customers").with(user("staff")).param("name", "鈴木一朗")
                        .param("contact", "080-1111-2222"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("同じ連絡先の得意先がすでにいます")))
                .andExpect(content().string(containsString("鈴木一郎")))
                .andExpect(content().string(containsString("/admin/orders/new?customerId=4")))
                .andExpect(content().string(containsString("name=\"confirmed\"")))
                .andExpect(content().string(containsString("value=\"鈴木一朗\"")));
        verify(customers, never()).registerPhoneCustomer(anyString(), anyString());
    }

    @Test
    void 同じ連絡先の得意先がいても_それでも登録すると登録できる() throws Exception {
        when(customers.registerPhoneCustomer("鈴木一朗", "080-1111-2222")).thenReturn(9L);

        mvc.perform(post("/admin/orders/customers").with(user("staff")).param("name", "鈴木一朗")
                        .param("contact", "080-1111-2222").param("confirmed", "true"))
                .andExpect(redirectedUrl("/admin/orders/new?customerId=9"));
    }

    @Test
    void 電話の客の登録の誤りは_画面に示される() throws Exception {
        when(customers.registerPhoneCustomer("鈴木一郎", "")).thenThrow(
                new CustomerService.CustomerViolation("contact", "連絡先を入力してください"));
        when(customers.registerPhoneCustomer("", "080-1111-2222")).thenThrow(
                new CustomerService.CustomerViolation("name", "氏名を入力してください"));

        mvc.perform(post("/admin/orders/customers").with(user("staff")).param("name", "鈴木一郎").param("contact", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("連絡先を入力してください")))
                .andExpect(content().string(containsString("value=\"鈴木一郎\"")));
        mvc.perform(post("/admin/orders/customers").with(user("staff")).param("name", "").param("contact", "080-1111-2222"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("氏名を入力してください")));
    }

    @Test
    void 電話の客の登録で_画面にない項目の違反が来ても_500にならず_画面に示される() throws Exception {
        when(customers.registerPhoneCustomer("鈴木一郎", "080-1111-2222")).thenThrow(
                new CustomerService.CustomerViolation("unknownField", "登録できない得意先です"));

        mvc.perform(post("/admin/orders/customers").with(user("staff")).param("name", "鈴木一郎")
                        .param("contact", "080-1111-2222").param("confirmed", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("登録できない得意先です")))
                .andExpect(content().string(containsString("value=\"鈴木一郎\"")));
    }

    @Test
    void 在庫が足りずに拒否されたら_得意先を保ったまま注文の入力を示す() throws Exception {
        when(customers.detail(7L)).thenReturn(Optional.of(new CustomerService.CustomerDetail(sato(), List.of())));
        when(orders.place(any())).thenReturn(new PlaceResult.Rejected("バラ", LocalDate.of(2026, 6, 9)));

        mvc.perform(post("/admin/orders").with(user("staff")).param("orderKey", "key-3").param("customerId", "7")
                        .param("productId", "10").param("deliveryDate", "2026-06-10").param("destinationName", "山田花子")
                        .param("destinationAddress", "東京都千代田区 1-1").param("destinationPhone", "03"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("在庫が")))
                .andExpect(content().string(containsString("佐藤花子")))
                .andExpect(content().string(containsString("name=\"customerId\"")));
    }

    // ---- 得意先の注文: 過去の届け先から選ぶ（US-15） ----

    @Test
    void 注文画面は_過去の届け先を一覧し_選ぶリンクを出す() throws Exception {
        when(customers.destinations(5L)).thenReturn(List.of(
                new CustomerService.DestinationView(3L, "山田花子", "東京都千代田区 1-1", "03-0000-0000")));

        mvc.perform(get("/shop/products/10/order").with(user("hana")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("過去の届け先から選ぶ")))
                .andExpect(content().string(containsString("山田花子")))
                .andExpect(content().string(containsString("東京都千代田区 1-1")))
                .andExpect(content().string(containsString("formaction=\"/shop/products/10/order\"")))
                .andExpect(content().string(containsString("name=\"destinationId\"")));
    }

    @Test
    void 届け先を選んでも_入力済みの届け日とメッセージは消えない() throws Exception {
        when(customers.destinations(5L)).thenReturn(List.of(
                new CustomerService.DestinationView(3L, "山田花子", "東京都千代田区 1-1", "03-0000-0000")));
        when(customers.findDestination(5L, 3L)).thenReturn(Optional.of(
                new CustomerService.DestinationView(3L, "山田花子", "東京都千代田区 1-1", "03-0000-0000")));

        mvc.perform(get("/shop/products/10/order").with(user("hana")).param("orderKey", "key-2")
                        .param("deliveryDate", "2027-01-10").param("message", "いつもありがとう")
                        .param("destinationId", "3"))
                .andExpect(content().string(containsString("value=\"2027-01-10\"")))
                .andExpect(content().string(containsString("いつもありがとう")))
                .andExpect(content().string(containsString("value=\"key-2\"")))
                .andExpect(content().string(containsString("value=\"山田花子\"")));
    }

    @Test
    void 過去の届け先を選ぶと_入力済みで開く() throws Exception {
        when(customers.destinations(5L)).thenReturn(List.of(
                new CustomerService.DestinationView(3L, "山田花子", "東京都千代田区 1-1", "03-0000-0000")));
        when(customers.findDestination(5L, 3L)).thenReturn(Optional.of(
                new CustomerService.DestinationView(3L, "山田花子", "東京都千代田区 1-1", "03-0000-0000")));

        mvc.perform(get("/shop/products/10/order").with(user("hana")).param("destinationId", "3"))
                .andExpect(content().string(containsString("value=\"山田花子\"")))
                .andExpect(content().string(containsString("value=\"東京都千代田区 1-1\"")))
                .andExpect(content().string(containsString("value=\"03-0000-0000\"")));
    }

    @Test
    void 他の得意先の届け先の指定は_入力済みにならない() throws Exception {
        when(customers.destinations(5L)).thenReturn(List.of());
        when(customers.findDestination(5L, 77L)).thenReturn(Optional.empty());   // 他人の届け先は、自分の ID では読めない

        mvc.perform(get("/shop/products/10/order").with(user("hana")).param("destinationId", "77"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("鈴木太郎"))))
                .andExpect(content().string(containsString("保存された届け先はまだありません")));
    }
}
