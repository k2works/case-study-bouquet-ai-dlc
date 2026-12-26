package com.example.bouquet.order.adapter.web;

import com.example.bouquet.PermitAllSecurityTestConfig;
import com.example.bouquet.customer.application.CustomerService;
import com.example.bouquet.customer.application.CustomerService.CustomerDetail;
import com.example.bouquet.customer.application.CustomerService.CustomerSummary;
import com.example.bouquet.customer.application.CustomerService.CustomerViolation;
import com.example.bouquet.customer.application.CustomerService.DestinationView;
import com.example.bouquet.order.application.OrderService;
import com.example.bouquet.order.application.OrderService.LineView;
import com.example.bouquet.order.application.OrderService.OrderView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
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

/** 得意先の管理画面（A-16）の Web 層テスト。画面に描画された内容まで確かめる（Bolt 4 の学び）。 */
@WebMvcTest(AdminCustomerController.class)
@Import(PermitAllSecurityTestConfig.class)
class AdminCustomerControllerTest {

    @Autowired
    MockMvc mvc;
    @MockitoBean
    CustomerService customers;
    @MockitoBean
    OrderService orders;

    private static final CustomerSummary SATO = new CustomerSummary(7L, "佐藤花子", "090-1234-5678", false);
    private static final DestinationView YAMADA = new DestinationView(3L, "山田花子", "東京都千代田区 1-1", "03-0000-0000");

    @BeforeEach
    void setUp() {
        when(customers.detail(7L)).thenReturn(Optional.of(new CustomerDetail(SATO, List.of(YAMADA))));
        when(orders.listByCustomer(7L)).thenReturn(List.of(new OrderView(1L, 7L, "佐藤花子", 10L, "バラの花束", 5000,
                LocalDate.of(2026, 6, 10), LocalDate.of(2026, 6, 9), "山田花子", "東京都千代田区 1-1", "03-0000-0000",
                null, "受注済", 0, LocalDateTime.of(2026, 6, 1, 10, 0), List.of(new LineView(1L, "バラ", 3)))));
    }

    @Test
    void 検索すると_一致した得意先が一覧される() throws Exception {
        when(customers.search("佐藤")).thenReturn(List.of(SATO));

        mvc.perform(get("/admin/customers").with(user("staff")).param("q", "佐藤"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("佐藤花子")))
                .andExpect(content().string(containsString("090-1234-5678")))
                .andExpect(content().string(containsString("/admin/customers/7")))
                .andExpect(content().string(not(containsString("該当する得意先はありません"))));
    }

    @Test
    void 一致する得意先がなければ_該当なしと示す() throws Exception {
        when(customers.search("山本")).thenReturn(List.of());

        mvc.perform(get("/admin/customers").with(user("staff")).param("q", "山本"))
                .andExpect(content().string(containsString("該当する得意先はありません")));
    }

    @Test
    void 一覧が上限に達したら_上限で打ち切ったことを示す() throws Exception {
        List<CustomerSummary> hundred = java.util.stream.IntStream.rangeClosed(1, CustomerService.SEARCH_LIMIT)
                .mapToObj(i -> new CustomerSummary(i, "得意先" + i, "090-0000-" + i, false)).toList();
        when(customers.search("得意先")).thenReturn(hundred);

        mvc.perform(get("/admin/customers").with(user("staff")).param("q", "得意先"))
                .andExpect(content().string(containsString("最初の 100 件だけを示しています")));
    }

    @Test
    void 一覧が上限に満たなければ_打ち切りは示さない() throws Exception {
        when(customers.search("佐藤")).thenReturn(List.of(SATO));

        mvc.perform(get("/admin/customers").with(user("staff")).param("q", "佐藤"))
                .andExpect(content().string(not(containsString("だけを示しています"))));
    }

    @Test
    void 電話の客の詳細は_連絡先が必須と示し_ログインのある得意先では示さない() throws Exception {
        mvc.perform(get("/admin/customers/7").with(user("staff")))
                .andExpect(content().string(containsString("連絡先（必須）")));

        when(customers.detail(8L)).thenReturn(Optional.of(new CustomerDetail(
                new CustomerSummary(8L, "鈴木一郎", "080-1111-2222", true), List.of())));
        when(orders.listByCustomer(8L)).thenReturn(List.of());
        mvc.perform(get("/admin/customers/8").with(user("staff")))
                .andExpect(content().string(not(containsString("連絡先（必須）"))));
    }

    @Test
    void 詳細は_情報と届け先と注文履歴を描画する() throws Exception {
        mvc.perform(get("/admin/customers/7").with(user("staff")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"佐藤花子\"")))
                .andExpect(content().string(containsString("value=\"090-1234-5678\"")))
                .andExpect(content().string(containsString("山田花子")))
                .andExpect(content().string(containsString("東京都千代田区 1-1")))
                .andExpect(content().string(containsString("03-0000-0000")))
                .andExpect(content().string(containsString("2026-06-10")))
                .andExpect(content().string(containsString("バラの花束")))
                .andExpect(content().string(containsString("/admin/orders/new?customerId=7")));
    }

    @Test
    void 届け先も注文履歴もなければ_それぞれなしと示す() throws Exception {
        when(customers.detail(8L)).thenReturn(Optional.of(new CustomerDetail(
                new CustomerSummary(8L, "鈴木一郎", "080-1111-2222", false), List.of())));
        when(orders.listByCustomer(8L)).thenReturn(List.of());

        mvc.perform(get("/admin/customers/8").with(user("staff")))
                .andExpect(content().string(containsString("届け先はありません")))
                .andExpect(content().string(containsString("注文履歴はありません")));
    }

    @Test
    void 存在しない得意先の詳細は見つからない() throws Exception {
        when(customers.detail(99L)).thenReturn(Optional.empty());

        mvc.perform(get("/admin/customers/99").with(user("staff"))).andExpect(status().isNotFound());
    }

    @Test
    void 修正すると_更新して詳細へ戻る() throws Exception {
        mvc.perform(post("/admin/customers/7").with(user("staff")).param("name", "佐藤花子").param("contact", "090-9999-0000"))
                .andExpect(redirectedUrl("/admin/customers/7"))
                .andExpect(flash().attribute("message", "得意先の情報を修正しました"));

        verify(customers).update(7L, "佐藤花子", "090-9999-0000");
    }

    @Test
    void 氏名が欠けていれば_更新されず_誤りが描画される() throws Exception {
        org.mockito.Mockito.doThrow(new CustomerViolation("name", "氏名を入力してください"))
                .when(customers).update(eq(7L), eq(""), any());

        mvc.perform(post("/admin/customers/7").with(user("staff")).param("name", "").param("contact", "090-9999-0000"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("氏名を入力してください")))
                .andExpect(content().string(containsString("value=\"090-9999-0000\"")));
    }

    @Test
    void 届け先の削除は_確認画面を経る() throws Exception {
        when(customers.findDestination(7L, 3L)).thenReturn(Optional.of(YAMADA));

        mvc.perform(get("/admin/customers/7/destinations/3/delete").with(user("staff")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("山田花子")))
                .andExpect(content().string(containsString("過去の受注の届け先は変わりません")));
        verify(customers, never()).deleteDestination(anyLong(), anyLong());

        when(customers.deleteDestination(7L, 3L)).thenReturn(true);
        mvc.perform(post("/admin/customers/7/destinations/3/delete").with(user("staff")))
                .andExpect(redirectedUrl("/admin/customers/7"))
                .andExpect(flash().attribute("message", "届け先を削除しました"));
    }

    @Test
    void 存在しない届け先の確認と削除は見つからない() throws Exception {
        when(customers.findDestination(7L, 77L)).thenReturn(Optional.empty());
        when(customers.deleteDestination(7L, 77L)).thenReturn(false);

        mvc.perform(get("/admin/customers/7/destinations/77/delete").with(user("staff")))
                .andExpect(status().isNotFound());
        mvc.perform(post("/admin/customers/7/destinations/77/delete").with(user("staff")))
                .andExpect(status().isNotFound());
    }
}
