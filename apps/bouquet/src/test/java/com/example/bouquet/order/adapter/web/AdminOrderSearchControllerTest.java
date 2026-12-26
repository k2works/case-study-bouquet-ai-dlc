package com.example.bouquet.order.adapter.web;

import com.example.bouquet.PermitAllSecurityTestConfig;
import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.customer.application.CustomerService;
import com.example.bouquet.order.application.OrderService;
import com.example.bouquet.order.application.OrderService.LineView;
import com.example.bouquet.order.application.OrderService.OrderView;
import com.example.bouquet.order.domain.model.order.OrderSearch;
import com.example.bouquet.order.domain.model.order.OrderStatus;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 受注の絞り込み（A-14）と詳細の変更回数（A-10）の Web 層テスト。結果は描画された内容まで確かめる。 */
@WebMvcTest(AdminOrderController.class)
@Import({PermitAllSecurityTestConfig.class, AdminOrderSearchControllerTest.FixedClockConfig.class})
class AdminOrderSearchControllerTest {

    /** 受注一覧の「本日出荷」「明日出荷」の日付に使う時計（このテストでは日付は確かめない）。 */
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

    private static OrderView view(long id, String name, LocalDate delivery, String statusLabel, int changeCount) {
        return new OrderView(id, 5L, "花子", 10L, "バラの花束", 5000, delivery, delivery.minusDays(1), name,
                "東京都千代田区 1-1", "03-0000-0000", "おめでとう", statusLabel, changeCount,
                LocalDateTime.of(2026, 6, 1, 10, 0), List.of(new LineView(1L, "バラ", 3)));
    }

    private OrderSearch searched() {
        ArgumentCaptor<OrderSearch> captor = ArgumentCaptor.forClass(OrderSearch.class);
        verify(orders).search(captor.capture());
        return captor.getValue();
    }

    @Test
    void 条件なしの一覧は_すべての受注を絞り込みのフォームとともに表示する() throws Exception {
        when(orders.search(any())).thenReturn(List.of(
                view(7L, "山田花子", LocalDate.of(2026, 6, 10), "受注済", 0),
                view(8L, "鈴木一郎", LocalDate.of(2026, 6, 12), "出荷済", 1)));

        mvc.perform(get("/admin/orders").with(user("staff")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("山田花子")))
                .andExpect(content().string(containsString("鈴木一郎")))
                .andExpect(content().string(containsString("name=\"shipFrom\"")))
                .andExpect(content().string(containsString("name=\"shipTo\"")))
                .andExpect(content().string(containsString("name=\"deliveryFrom\"")))
                .andExpect(content().string(containsString("name=\"deliveryTo\"")))
                .andExpect(content().string(containsString("<option value=\"ORDERED\">受注済</option>")))
                .andExpect(content().string(containsString("<option value=\"SHIPPED\">出荷済</option>")))
                .andExpect(content().string(containsString("2 件")));
        assertThat(searched().isEmpty()).isTrue();
    }

    @Test
    void 出荷日と状態で絞り込み_指定した条件を入力済みで表示する() throws Exception {
        when(orders.search(any())).thenReturn(List.of(view(7L, "山田花子", LocalDate.of(2026, 6, 10), "受注済", 0)));

        mvc.perform(get("/admin/orders").with(user("staff"))
                        .param("shipFrom", "2026-06-09").param("shipTo", "2026-06-11").param("status", "ORDERED"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"2026-06-09\"")))
                .andExpect(content().string(containsString("value=\"2026-06-11\"")))
                .andExpect(content().string(containsString("<option value=\"ORDERED\" selected=\"selected\">受注済</option>")))
                .andExpect(content().string(containsString("山田花子")))
                .andExpect(content().string(containsString("1 件")));
        OrderSearch search = searched();
        assertThat(search).isEqualTo(OrderSearch.of(LocalDate.of(2026, 6, 9), LocalDate.of(2026, 6, 11), null, null,
                OrderStatus.ORDERED));
    }

    @Test
    void 届け日の期間と出荷済で絞り込める() throws Exception {
        when(orders.search(any())).thenReturn(List.of());

        mvc.perform(get("/admin/orders").with(user("staff"))
                        .param("deliveryFrom", "2026-06-10").param("deliveryTo", "2026-06-10")
                        .param("status", "SHIPPED"))
                .andExpect(status().isOk());
        assertThat(searched()).isEqualTo(OrderSearch.of(null, null, LocalDate.of(2026, 6, 10),
                LocalDate.of(2026, 6, 10), OrderStatus.SHIPPED));
    }

    @Test
    void 空の条件は絞り込まない() throws Exception {
        when(orders.search(any())).thenReturn(List.of());

        mvc.perform(get("/admin/orders").with(user("staff"))
                        .param("shipFrom", "").param("shipTo", " ").param("status", ""))
                .andExpect(status().isOk());
        assertThat(searched().isEmpty()).isTrue();
    }

    @Test
    void 該当がなければ_該当なしと示す() throws Exception {
        when(orders.search(any())).thenReturn(List.of());

        mvc.perform(get("/admin/orders").with(user("staff")).param("status", "SHIPPED"))
                .andExpect(content().string(containsString("該当する受注はありません")))
                .andExpect(content().string(containsString("0 件")));
    }

    @Test
    void 日付の形式の誤りは_誤りを示し_全件を出さない() throws Exception {
        mvc.perform(get("/admin/orders").with(user("staff")).param("shipFrom", "6月9日"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("出荷日（開始）は 2026-06-10 の形式で入力してください")))
                .andExpect(content().string(containsString("value=\"6月9日\"")))
                .andExpect(content().string(not(containsString("該当する受注はありません"))));
        verify(orders, never()).search(any());
    }

    @Test
    void 期間の終了が開始より前なら_誤りを示し_全件を出さない() throws Exception {
        mvc.perform(get("/admin/orders").with(user("staff"))
                        .param("deliveryFrom", "2026-06-12").param("deliveryTo", "2026-06-10"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("届け日の終了は、開始と同じか後の日にしてください")))
                .andExpect(content().string(containsString("value=\"2026-06-12\"")));
        verify(orders, never()).search(any());
    }

    @Test
    void 状態が不明なら_誤りを示す() throws Exception {
        mvc.perform(get("/admin/orders").with(user("staff")).param("status", "CANCELLED"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("状態を選んでください")));
        verify(orders, never()).search(any());
    }

    @Test
    void 一覧の詳細へのリンクは_絞り込みの条件を持つ() throws Exception {
        when(orders.search(any())).thenReturn(List.of(view(7L, "山田花子", LocalDate.of(2026, 6, 10), "受注済", 0)));

        mvc.perform(get("/admin/orders").with(user("staff")).param("shipFrom", "2026-06-09"))
                .andExpect(content().string(containsString("/admin/orders/7?")))
                .andExpect(content().string(containsString("shipFrom=2026-06-09")));
    }

    @Test
    void 詳細は届け日の変更回数を表示し_一覧へは条件を保って戻れる() throws Exception {
        when(orders.findById(7L)).thenReturn(Optional.of(view(7L, "山田花子", LocalDate.of(2026, 6, 10), "受注済", 2)));

        mvc.perform(get("/admin/orders/7").with(user("staff"))
                        .param("shipFrom", "2026-06-09").param("status", "ORDERED"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("届け日の変更回数")))
                .andExpect(content().string(containsString("2 回")))
                .andExpect(content().string(containsString("山田花子")))
                .andExpect(content().string(containsString("href=\"/admin/orders?")))
                .andExpect(content().string(containsString("shipFrom=2026-06-09")))
                .andExpect(content().string(containsString("status=ORDERED")));
    }
}
