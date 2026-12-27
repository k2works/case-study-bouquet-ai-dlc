package com.example.bouquet.datechange.adapter.web;

import com.example.bouquet.PermitAllSecurityTestConfig;
import com.example.bouquet.datechange.application.DateChangeService;
import com.example.bouquet.datechange.application.DateChangeService.DayView;
import com.example.bouquet.datechange.application.DateChangeService.DecisionResult;
import com.example.bouquet.datechange.application.DateChangeService.DecisionView;
import com.example.bouquet.datechange.application.DateChangeService.ItemTrend;
import com.example.bouquet.datechange.application.DateChangeService.RequestView;
import com.example.bouquet.order.application.OrderService.LineView;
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
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** スタッフの届け日変更の判断（A-15）の Web 層テスト。成功・不可・不足・判断済みを、描画された内容まで確かめる。 */
@WebMvcTest(DateChangeAdminController.class)
@Import({PermitAllSecurityTestConfig.class, DateChangeAdminControllerTest.FixedClockConfig.class})
class DateChangeAdminControllerTest {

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

    private static RequestView request(long id, boolean open, String status) {
        return new RequestView(id, 7L, 5L, "花子", "バラの花束", LocalDate.of(2026, 6, 10), LocalDate.of(2026, 6, 12), 1,
                status, open, LocalDateTime.of(2026, 6, 1, 9, 30), null, List.of(new LineView(1L, "バラ", 3)));
    }

    private static DecisionView decision(boolean canConfirm) {
        List<DayView> days = List.of(
                new DayView(LocalDate.of(2026, 6, 10), 8, 0, 0, 0, false),
                new DayView(LocalDate.of(2026, 6, 11), 2, 0, 0, 0, true));
        return new DecisionView(request(3L, true, "申込中"), LocalDate.of(2026, 6, 11),
                List.of(new ItemTrend(1L, "バラ", 3, days)), canConfirm,
                canConfirm ? null : "バラ", canConfirm ? null : LocalDate.of(2026, 6, 11), "090-1234-5678");
    }

    @Test
    void 申込中の一覧を示す() throws Exception {
        when(changes.openRequests()).thenReturn(List.of(request(3L, true, "申込中")));

        mvc.perform(get("/admin/date-change-requests").with(user("staff")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("花子")))
                .andExpect(content().string(containsString("2026-06-12")))
                .andExpect(content().string(containsString("/admin/date-change-requests/3")));
    }

    @Test
    void 申込中がなければ_その旨を示す() throws Exception {
        when(changes.openRequests()).thenReturn(List.of());

        mvc.perform(get("/admin/date-change-requests").with(user("staff")))
                .andExpect(content().string(containsString("申込中の届け日の変更はありません")));
    }

    @Test
    void 判断の画面は_在庫推移と不足の印と必要数量を描画する() throws Exception {
        when(changes.decisionView(3L)).thenReturn(Optional.of(decision(true)));

        mvc.perform(get("/admin/date-change-requests/3").with(user("staff")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("バラの花束")))
                .andExpect(content().string(containsString("2026-06-11")))
                .andExpect(content().string(containsString("必要 3 本")))
                .andExpect(content().string(containsString("不足")))
                .andExpect(content().string(containsString("/admin/date-change-requests/3/confirm")))
                .andExpect(content().string(containsString("/admin/date-change-requests/3/reject")));
    }

    @Test
    void 足りないと試算されたら_不足の単品と日を示す() throws Exception {
        when(changes.decisionView(3L)).thenReturn(Optional.of(decision(false)));

        mvc.perform(get("/admin/date-change-requests/3").with(user("staff")))
                .andExpect(content().string(containsString("確定できない見込み")))
                .andExpect(content().string(containsString("バラ")));
    }

    @Test
    void 判断済みの申込には_確定と不可のボタンを出さない() throws Exception {
        DecisionView done = new DecisionView(request(3L, false, "確定"), LocalDate.of(2026, 6, 11), List.of(), false,
                null, null, "");
        when(changes.decisionView(3L)).thenReturn(Optional.of(done));

        mvc.perform(get("/admin/date-change-requests/3").with(user("staff")))
                .andExpect(content().string(containsString("確定")))
                .andExpect(content().string(not(containsString("/confirm"))));
    }

    @Test
    void 存在しない申込は_見つからない() throws Exception {
        when(changes.decisionView(99L)).thenReturn(Optional.empty());

        mvc.perform(get("/admin/date-change-requests/99").with(user("staff"))).andExpect(status().isNotFound());
    }

    @Test
    void 確定すると_結果を示して一覧へ戻る() throws Exception {
        when(changes.confirm(3L, "staff")).thenReturn(new DecisionResult.Confirmed());
        when(changes.findRequest(3L)).thenReturn(Optional.of(request(3L, false, "確定")));

        mvc.perform(post("/admin/date-change-requests/3/confirm").with(user("staff")))
                .andExpect(redirectedUrl("/admin/date-change-requests"))
                .andExpect(flash().attribute("message", "届け日の変更を確定しました（受注 7）"));
    }

    @Test
    void 在庫が足りなければ_不可になったことと不足を示す() throws Exception {
        when(changes.confirm(3L, "staff")).thenReturn(
                new DecisionResult.ShortOfStock("バラ", LocalDate.of(2026, 6, 11)));
        when(changes.findRequest(3L)).thenReturn(Optional.of(request(3L, false, "不可")));

        mvc.perform(post("/admin/date-change-requests/3/confirm").with(user("staff")))
                .andExpect(redirectedUrl("/admin/date-change-requests"))
                .andExpect(flash().attribute("error",
                        "バラの在庫が 2026-06-11 に足りないため確定できませんでした。申込は不可にしました（受注 7）"));
    }

    @Test
    void すでに判断済みなら_その旨を示す() throws Exception {
        when(changes.confirm(3L, "staff")).thenReturn(new DecisionResult.AlreadyDecided("不可"));

        mvc.perform(post("/admin/date-change-requests/3/confirm").with(user("staff")))
                .andExpect(flash().attribute("error", "この申込はすでに判断済み（不可）です"));
    }

    @Test
    void 不可にすると_結果を示して一覧へ戻る() throws Exception {
        when(changes.reject(3L, "staff")).thenReturn(new DecisionResult.Rejected());
        when(changes.findRequest(3L)).thenReturn(Optional.of(request(3L, false, "不可")));

        mvc.perform(post("/admin/date-change-requests/3/reject").with(user("staff")))
                .andExpect(redirectedUrl("/admin/date-change-requests"))
                .andExpect(flash().attribute("message", "届け日の変更を不可にしました（受注 7）"));
    }

    @Test
    void 存在しない申込の判断は_見つからない() throws Exception {
        when(changes.findRequest(99L)).thenReturn(Optional.empty());
        when(changes.confirm(99L, "staff")).thenThrow(
                new DateChangeService.DateChangeViolation("requestId", "申込が見つかりません"));

        mvc.perform(post("/admin/date-change-requests/99/confirm").with(user("staff")))
                .andExpect(status().isNotFound());
    }

    @Test
    void 一覧に結果のメッセージが描画される() throws Exception {
        when(changes.openRequests()).thenReturn(List.of());

        mvc.perform(get("/admin/date-change-requests").with(user("staff"))
                        .flashAttr("message", "届け日の変更を確定しました（受注 7）")
                        .flashAttr("error", "在庫が足りません"))
                .andExpect(content().string(containsString("届け日の変更を確定しました（受注 7）")))
                .andExpect(content().string(containsString("在庫が足りません")));
    }

    @Test
    void 判断の画面には_得意先の連絡先を描画する() throws Exception {
        when(changes.decisionView(3L)).thenReturn(Optional.of(decision(true)));

        mvc.perform(get("/admin/date-change-requests/3").with(user("staff")))
                .andExpect(content().string(containsString("の連絡先")))
                .andExpect(content().string(containsString("090-1234-5678")));
    }

    @Test
    void 連絡先が未登録なら_その旨を示す() throws Exception {
        DecisionView noContact = new DecisionView(request(3L, true, "申込中"), LocalDate.of(2026, 6, 11), List.of(),
                true, null, null, "");
        when(changes.decisionView(3L)).thenReturn(Optional.of(noContact));

        mvc.perform(get("/admin/date-change-requests/3").with(user("staff")))
                .andExpect(content().string(containsString("（未登録）")));
    }

    @Test
    void 一覧には_判断を待つ申込の件数を示す() throws Exception {
        when(changes.openRequests()).thenReturn(List.of(request(3L, true, "申込中"), request(4L, true, "申込中")));

        mvc.perform(get("/admin/date-change-requests").with(user("staff")))
                .andExpect(content().string(containsString("2 件")))
                .andExpect(content().string(containsString("判断を待っています")));
    }

    @Test
    void 一覧と判断の画面を開くと_期限切れの申込を閉じてから示す() throws Exception {
        when(changes.openRequests()).thenReturn(List.of());
        when(changes.decisionView(3L)).thenReturn(Optional.of(decision(true)));

        mvc.perform(get("/admin/date-change-requests").with(user("staff"))).andExpect(status().isOk());
        mvc.perform(get("/admin/date-change-requests/3").with(user("staff"))).andExpect(status().isOk());

        org.mockito.Mockito.verify(changes, org.mockito.Mockito.times(2)).closeExpired();
    }

    @Test
    void 期限を過ぎていて確定できなかったときは_その理由を示す() throws Exception {
        when(changes.confirm(3L, "staff")).thenReturn(new DecisionResult.Expired());
        when(changes.findRequest(3L)).thenReturn(Optional.of(request(3L, false, "不可")));

        mvc.perform(post("/admin/date-change-requests/3/confirm").with(user("staff")))
                .andExpect(redirectedUrl("/admin/date-change-requests"))
                .andExpect(flash().attribute("error", "出荷日の当日以降（または出荷済）のため、確定できませんでした。申込は不可にしました（受注 7）"));
    }

    @Test
    void 閉じた申込があれば_一覧の上に知らせて_得意先への連絡を促す() throws Exception {
        when(changes.closeExpired()).thenReturn(List.of(request(3L, false, "不可")));
        when(changes.openRequests()).thenReturn(List.of());

        mvc.perform(get("/admin/date-change-requests").with(user("staff")))
                .andExpect(content().string(containsString("不可で閉じました")))
                .andExpect(content().string(containsString("受注 7")))
                .andExpect(content().string(containsString("得意先へご連絡ください")))
                .andExpect(content().string(containsString("/admin/date-change-requests/3")));
    }

    @Test
    void 一覧と判断の画面は_申込を読む前に期限切れを閉じる() throws Exception {
        when(changes.openRequests()).thenReturn(List.of());
        when(changes.decisionView(3L)).thenReturn(Optional.of(decision(true)));
        org.mockito.InOrder order = org.mockito.Mockito.inOrder(changes);

        mvc.perform(get("/admin/date-change-requests").with(user("staff")));
        mvc.perform(get("/admin/date-change-requests/3").with(user("staff")));

        order.verify(changes).closeExpired();
        order.verify(changes).openRequests();
        order.verify(changes).closeExpired();
        order.verify(changes).decisionView(3L);
    }

    private static RequestView requestWithDelivery(long id, LocalDate delivery) {
        return new RequestView(id, 7L, 5L, "花子", "バラの花束", delivery, delivery.plusDays(2), 0, "申込中", true,
                LocalDateTime.of(2026, 5, 30, 9, 30), null, List.of(new LineView(1L, "バラ", 3)));
    }

    @Test
    void 元の出荷日が明日以前の申込にだけ_本日中に判断の印を出す() throws Exception {
        // 今日は 6/1。届け日 6/3（出荷日 6/2＝明日）は印あり、6/4（出荷日 6/3）は印なし
        when(changes.openRequests()).thenReturn(List.of(requestWithDelivery(3L, LocalDate.of(2026, 6, 3))));
        String urgent = mvc.perform(get("/admin/date-change-requests").with(user("staff"))).andReturn().getResponse()
                .getContentAsString();
        when(changes.openRequests()).thenReturn(List.of(requestWithDelivery(4L, LocalDate.of(2026, 6, 4))));
        String relaxed = mvc.perform(get("/admin/date-change-requests").with(user("staff"))).andReturn().getResponse()
                .getContentAsString();

        org.assertj.core.api.Assertions.assertThat(urgent).contains("本日中に判断");
        org.assertj.core.api.Assertions.assertThat(relaxed).doesNotContain("本日中に判断");
    }

    @Test
    void 希望の届け日が近い申込も_本日中に判断の印を出す() throws Exception {
        // 元の届け日は先でも、希望の届け日が 6/2（出荷日 6/1＝今日）なら、今日が最後の判断の日
        RequestView early = new RequestView(5L, 7L, 5L, "花子", "バラの花束", LocalDate.of(2026, 6, 20),
                LocalDate.of(2026, 6, 2), 0, "申込中", true, LocalDateTime.of(2026, 5, 30, 9, 30), null,
                List.of(new LineView(1L, "バラ", 3)));
        when(changes.openRequests()).thenReturn(List.of(early));

        mvc.perform(get("/admin/date-change-requests").with(user("staff")))
                .andExpect(content().string(containsString("本日中に判断")));
    }
}
