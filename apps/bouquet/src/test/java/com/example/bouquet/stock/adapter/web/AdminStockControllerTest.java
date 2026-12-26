package com.example.bouquet.stock.adapter.web;

import com.example.bouquet.stock.application.StockService;
import com.example.bouquet.stock.application.StockService.ItemProjection;
import com.example.bouquet.stock.domain.model.DomainViolation;
import com.example.bouquet.stock.domain.model.disposal.DisposalReason;
import com.example.bouquet.stock.domain.model.itemstock.ItemStock;
import com.example.bouquet.stock.domain.model.itemstock.ItemStockId;
import com.example.bouquet.stock.domain.model.lot.Lot;
import com.example.bouquet.stock.domain.model.simulation.DayProjection;
import com.example.bouquet.stock.domain.model.simulation.Projection;
import com.example.bouquet.PermitAllSecurityTestConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 在庫推移（A-06）と廃棄の登録（A-18）の Web 層テスト。業務ロジックは StockService のモックで置き換える。今日は 2026-06-01。 */
@WebMvcTest({AdminStockController.class, AdminDisposalController.class})
@Import({PermitAllSecurityTestConfig.class, AdminStockControllerTest.FixedClock.class})
class AdminStockControllerTest {

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-06-01T00:00:00Z"), ZoneId.of("UTC"));
        }
    }

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 1);

    @Autowired
    MockMvc mvc;
    @MockitoBean
    StockService stock;

    private static LocalDate d(int day) {
        return LocalDate.of(2026, 6, day);
    }

    private static ItemProjection rose() {
        Projection projection = new Projection(List.of(
                new DayProjection(d(1), 10, 0, 0, 0),
                new DayProjection(d(2), 4, 0, 6, 0),
                new DayProjection(d(3), 0, 0, 8, 6)), List.of(d(3)));
        return new ItemProjection(1L, "バラ", projection);
    }

    private static ItemStock roseStock() {
        return ItemStock.restore(new ItemStockId(1L), 0,
                List.of(new Lot(11L, d(1), d(8), 10), new Lot(12L, d(1), d(2), 0)), List.of(), List.of(), List.of());
    }

    @BeforeEach
    void setUp() {
        when(stock.projectAll(any(), any())).thenReturn(List.of(rose()));
        when(stock.projectionOf(eq(1L), any(), any())).thenReturn(rose());
        when(stock.stockOf(1L)).thenReturn(roseStock());
    }

    @Test
    void 全単品の在庫推移は今日から30日で表示する() throws Exception {
        mvc.perform(get("/admin/stock"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("バラ")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("在庫予定数")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("廃棄予定")));
        verify(stock).projectAll(TODAY, TODAY.plusDays(29));
    }

    @Test
    void 不足の日は色だけでなく文字でも示す() throws Exception {
        mvc.perform(get("/admin/stock/1"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("不足")));
    }

    @Test
    void 不足の日と廃棄予定の日の行は_記号と文字で区別して強調する() throws Exception {
        String html = mvc.perform(get("/admin/stock/1")).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();

        // 6/3 は不足かつ廃棄予定。6/1・6/2 はどちらでもない。
        assertThat(rowOf(html, "2026-06-03")).contains("class=\"shortage expiring\"").contains("▲ 不足")
                .contains("● 廃棄予定");
        assertThat(rowOf(html, "2026-06-02")).doesNotContain("shortage").doesNotContain("expiring")
                .doesNotContain("▲").doesNotContain("●");
        assertThat(rowOf(html, "2026-06-01")).doesNotContain("shortage").doesNotContain("expiring");
    }

    @Test
    void 単品ごとの要約は_最初の不足日と廃棄予定の合計を示す() throws Exception {
        mvc.perform(get("/admin/stock"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("最初の不足日: 2026-06-03")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("廃棄予定の合計: 6")));
    }

    @Test
    void 不足も廃棄予定もない単品の要約は_不足なしと0を示す() throws Exception {
        Projection calm = new Projection(List.of(new DayProjection(d(1), 10, 0, 0, 0)), List.of());
        when(stock.projectAll(any(), any())).thenReturn(List.of(new ItemProjection(1L, "バラ", calm)));

        mvc.perform(get("/admin/stock"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("最初の不足日: なし")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("廃棄予定の合計: 0")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("class=\"shortage"))));
    }

    private static String rowOf(String html, String date) {
        int at = html.indexOf("<td>" + date + "</td>");
        assertThat(at).as(date + " の行が表示されること").isPositive();
        int start = html.lastIndexOf("<tr", at);
        return html.substring(start, html.indexOf("</tr>", at));
    }

    @Test
    void 期間を指定して単品の在庫推移を表示する() throws Exception {
        mvc.perform(get("/admin/stock/1").param("from", "2026-06-02").param("to", "2026-06-10"))
                .andExpect(status().isOk());
        verify(stock).projectionOf(1L, d(2), d(10));
    }

    @Test
    void 終了日が開始日より前なら既定の期間にする() throws Exception {
        mvc.perform(get("/admin/stock/1").param("from", "2026-06-10").param("to", "2026-06-02"))
                .andExpect(status().isOk());
        verify(stock).projectionOf(1L, d(10), d(10).plusDays(29));
    }

    @Test
    void 単品の画面には残りのあるロットと廃棄への導線を示す() throws Exception {
        mvc.perform(get("/admin/stock/1"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/admin/stock/1/disposals")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("2026-06-08")));
    }

    @Test
    void 登録されていない単品は見つからない() throws Exception {
        when(stock.projectionOf(eq(99L), any(), any())).thenThrow(new DomainViolation("itemId", "登録されていない単品です"));

        mvc.perform(get("/admin/stock/99")).andExpect(status().isNotFound());
    }

    @Test
    void 廃棄の登録画面は残りのあるロットだけを選ばせる() throws Exception {
        mvc.perform(get("/admin/stock/1/disposals"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"lotId\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("value=\"11\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("value=\"12\""))));
    }

    @Test
    void 廃棄の理由は未選択から始まり_選び忘れに気づける() throws Exception {
        String html = mvc.perform(get("/admin/stock/1/disposals"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // 先頭は「選択してください」（空の値）で、それが選ばれている。実際の理由は最初から選ばれていない
        org.assertj.core.api.Assertions.assertThat(html)
                .contains("<option value=\"\" selected=\"selected\">選択してください</option>")
                .doesNotContainPattern("<option value=\"[A-Z_]+\" selected");
    }

    @Test
    void 理由を選ばずに送ると誤りを示し_登録しない() throws Exception {
        mvc.perform(post("/admin/stock/1/disposals")
                        .param("lotId", "11").param("quantity", "3").param("reason", "").param("note", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("理由を選んでください")));
        verify(stock, never()).dispose(anyLong(), anyLong(), anyInt(), any(), any());
    }

    @Test
    void 廃棄を登録すると在庫推移へ戻り_成功メッセージを一度だけ示す() throws Exception {
        mvc.perform(post("/admin/stock/1/disposals")
                        .param("lotId", "11").param("quantity", "3").param("reason", "DAMAGED").param("note", ""))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/stock/1"))
                .andExpect(flash().attributeExists("message"));
        verify(stock).dispose(1L, 11L, 3, DisposalReason.DAMAGED, "");
    }

    @Test
    void その他で説明がなければ_入力を保持して誤りを示す() throws Exception {
        org.mockito.Mockito.doThrow(new DomainViolation("note", "理由が「その他」のときは、説明を入力してください"))
                .when(stock).dispose(eq(1L), eq(11L), eq(3), eq(DisposalReason.OTHER), any());

        mvc.perform(post("/admin/stock/1/disposals")
                        .param("lotId", "11").param("quantity", "3").param("reason", "OTHER").param("note", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("説明を入力してください")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("value=\"3\"")));
    }

    @Test
    void 数量が整数でなければ誤りを示し_登録しない() throws Exception {
        mvc.perform(post("/admin/stock/1/disposals")
                        .param("lotId", "11").param("quantity", "abc").param("reason", "DAMAGED").param("note", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("数量")));
        verify(stock, never()).dispose(anyLong(), anyLong(), anyInt(), any(), any());
    }

    @Test
    void ロットを選んでいなければ誤りを示す() throws Exception {
        mvc.perform(post("/admin/stock/1/disposals")
                        .param("lotId", "").param("quantity", "3").param("reason", "DAMAGED").param("note", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("ロットを選択")));
        verify(stock, never()).dispose(anyLong(), anyLong(), anyInt(), any(), isNull());
    }
}
