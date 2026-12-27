package com.example.bouquet.datechange.adapter.web;

import com.example.bouquet.PermitAllSecurityTestConfig;
import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.customer.application.CustomerService;
import com.example.bouquet.datechange.application.DateChangeService;
import com.example.bouquet.datechange.application.DateChangeService.StatusView;
import com.example.bouquet.order.adapter.web.AdminOrderController;
import com.example.bouquet.order.adapter.web.ShopController;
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
import java.util.Set;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

/** 届け日の変更の結果を、注文履歴・詳細と、受注の一覧・詳細に示す（受注の画面に、描画された内容まで）。 */
@WebMvcTest({ShopController.class, AdminOrderController.class})
@Import({PermitAllSecurityTestConfig.class, DateChangeStatusAdviceTest.FixedClockConfig.class})
class DateChangeStatusAdviceTest {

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
    DateChangeService changes;
    @MockitoBean
    OrderService orders;
    @MockitoBean
    CatalogService catalog;
    @MockitoBean
    CustomerService customers;

    private static OrderView view(long id) {
        return new OrderView(id, 5L, "花子", 10L, "バラの花束", 5000, LocalDate.of(2026, 6, 10),
                LocalDate.of(2026, 6, 9), "山田花子", "東京都千代田区 1-1", "03-0000-0000", "おめでとう", "受注済", 0,
                LocalDateTime.of(2026, 6, 1, 10, 0), List.of(new LineView(1L, "バラ", 3)));
    }

    private static StatusView expiredStatus() {
        return new StatusView("申込中", true, LocalDate.of(2026, 6, 12), false, false, true);
    }

    private static StatusView status(String label, boolean open) {
        return new StatusView(label, open, LocalDate.of(2026, 6, 12), "確定".equals(label), "不可".equals(label), false);
    }

    @BeforeEach
    void setUp() {
        when(customers.findCustomerId("hana")).thenReturn(Optional.of(5L));
        when(orders.findForCustomer(5L, 7L)).thenReturn(Optional.of(view(7L)));
        when(orders.findById(7L)).thenReturn(Optional.of(view(7L)));
        when(orders.listByCustomer(5L)).thenReturn(List.of(view(7L), view(8L)));
        when(orders.search(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(view(7L), view(8L)));
        when(changes.statusOf(anyLong())).thenReturn(Optional.empty());
        when(changes.openOrderIds()).thenReturn(Set.of());
    }

    @Test
    void 申込中なら_注文詳細に_申込中と希望の届け日を示す() throws Exception {
        when(changes.statusOf(7L)).thenReturn(Optional.of(status("申込中", true)));

        mvc.perform(get("/shop/orders/7").with(user("hana")))
                .andExpect(content().string(containsString("変更の申込中です")))
                .andExpect(content().string(containsString("2026-06-12")));
    }

    @Test
    void 確定なら_注文詳細に_変更したことを示す() throws Exception {
        when(changes.statusOf(7L)).thenReturn(Optional.of(status("確定", false)));

        mvc.perform(get("/shop/orders/7").with(user("hana")))
                .andExpect(content().string(containsString("届け日を変更しました")));
    }

    @Test
    void 不可なら_注文詳細に_元の届け日のままお届けすると示す() throws Exception {
        when(changes.statusOf(7L)).thenReturn(Optional.of(status("不可", false)));

        mvc.perform(get("/shop/orders/7").with(user("hana")))
                .andExpect(content().string(containsString("変更できませんでした。元の届け日のままお届けします")))
                .andExpect(content().string(containsString("出荷日までに変更を確定できませんでした")))
                .andExpect(content().string(not(containsString("在庫の都合"))))
                .andExpect(content().string(not(containsString("もう一度申し込めます"))));
    }

    @Test
    void 申込がなければ_結果の表示は出ない() throws Exception {
        mvc.perform(get("/shop/orders/7").with(user("hana")))
                .andExpect(content().string(not(containsString("変更の申込中です"))))
                .andExpect(content().string(not(containsString("届け日を変更しました"))))
                .andExpect(content().string(not(containsString("変更できませんでした"))));
    }

    @Test
    void 注文履歴は_申込中の受注だけに印を出す() throws Exception {
        when(changes.openOrderIds()).thenReturn(Set.of(7L));

        String html = mvc.perform(get("/shop/orders").with(user("hana"))).andReturn().getResponse()
                .getContentAsString();

        org.assertj.core.api.Assertions.assertThat(html.split("変更の申込中", -1).length - 1).isEqualTo(1);
    }

    @Test
    void 受注の一覧と詳細に_変更の申込中の印を出す() throws Exception {
        when(changes.openOrderIds()).thenReturn(Set.of(7L));
        when(changes.statusOf(7L)).thenReturn(Optional.of(status("申込中", true)));

        String list = mvc.perform(get("/admin/orders").with(user("staff"))).andReturn().getResponse()
                .getContentAsString();
        org.assertj.core.api.Assertions.assertThat(list.split("変更の申込中", -1).length - 1).isEqualTo(1);
        mvc.perform(get("/admin/orders/7").with(user("staff")))
                .andExpect(content().string(containsString("変更の申込中")))
                .andExpect(content().string(containsString("/admin/date-change-requests")));
    }

    @Test
    void 受注の詳細の印は_その申込の判断の画面へ直接つなぐ() throws Exception {
        when(changes.openOrderIds()).thenReturn(Set.of(7L));
        when(changes.openRequestIdOf(7L)).thenReturn(Optional.of(42L));
        when(changes.statusOf(7L)).thenReturn(Optional.of(status("申込中", true)));

        mvc.perform(get("/admin/orders/7").with(user("staff")))
                .andExpect(content().string(containsString("/admin/date-change-requests/42")));
    }

    @Test
    void 期限切れの申込は_得意先の詳細に受付終了と示し_申込中とは示さない() throws Exception {
        when(changes.statusOf(7L)).thenReturn(Optional.of(expiredStatus()));

        mvc.perform(get("/shop/orders/7").with(user("hana")))
                .andExpect(content().string(containsString("受付を終了しました（この申込は期限を過ぎました）。元の届け日のままお届けします")))
                .andExpect(content().string(not(containsString("申込中です"))));
    }

    @Test
    void 期限切れの申込は_スタッフの受注詳細に_期限切れの印で示す() throws Exception {
        when(changes.openOrderIds()).thenReturn(Set.of(7L));
        when(changes.openRequestIdOf(7L)).thenReturn(Optional.of(42L));
        when(changes.statusOf(7L)).thenReturn(Optional.of(expiredStatus()));

        mvc.perform(get("/admin/orders/7").with(user("staff")))
                .andExpect(content().string(containsString("期限切れ（要連絡）")))
                .andExpect(content().string(not(containsString("変更の申込中</span>"))));
    }

    @Test
    void 期限切れの印は_得意先の一覧には要連絡と出さず_スタッフの一覧には出す() throws Exception {
        when(changes.openOrderIds()).thenReturn(Set.of(7L));
        when(changes.statusOf(7L)).thenReturn(Optional.of(expiredStatus()));

        String shop = mvc.perform(get("/shop/orders").with(user("hana"))).andReturn().getResponse()
                .getContentAsString();
        String admin = mvc.perform(get("/admin/orders").with(user("staff"))).andReturn().getResponse()
                .getContentAsString();

        org.assertj.core.api.Assertions.assertThat(shop).contains("変更の受付終了").doesNotContain("要連絡");
        org.assertj.core.api.Assertions.assertThat(admin).contains("期限切れ（要連絡）");
    }
}
