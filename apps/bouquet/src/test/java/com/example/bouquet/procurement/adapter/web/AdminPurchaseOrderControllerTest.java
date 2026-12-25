package com.example.bouquet.procurement.adapter.web;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.application.CatalogService.ItemInfo;
import com.example.bouquet.catalog.application.CatalogService.SupplierInfo;
import com.example.bouquet.procurement.application.ProcurementService;
import com.example.bouquet.procurement.domain.model.DomainViolation;
import com.example.bouquet.procurement.domain.model.purchaseorder.Arrival;
import com.example.bouquet.procurement.domain.model.purchaseorder.OrderStatus;
import com.example.bouquet.procurement.domain.model.purchaseorder.PurchaseOrder;
import com.example.bouquet.procurement.domain.model.purchaseorder.PurchaseOrderId;
import com.example.bouquet.PermitAllSecurityTestConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 発注（A-07）と入荷の登録（A-08）の Web 層テスト。業務ロジックは ProcurementService のモックで置き換える。今日は 2026-06-04。 */
@WebMvcTest({AdminPurchaseOrderController.class, AdminArrivalController.class})
@Import({PermitAllSecurityTestConfig.class, AdminPurchaseOrderControllerTest.FixedClock.class})
class AdminPurchaseOrderControllerTest {

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-06-04T00:00:00Z"), ZoneId.of("UTC"));
        }
    }

    @Autowired
    MockMvc mvc;
    @MockitoBean
    ProcurementService procurement;
    @MockitoBean
    CatalogService catalog;

    private static LocalDate d(int day) {
        return LocalDate.of(2026, 6, day);
    }

    private PurchaseOrder ordered(long id, LocalDate expected) {
        return PurchaseOrder.restore(new PurchaseOrderId(id), 1L, 7L, 20, d(1), expected, OrderStatus.ORDERED, 0, null);
    }

    private PurchaseOrder received(long id) {
        return PurchaseOrder.restore(new PurchaseOrderId(id), 1L, 7L, 20, d(1), d(4), OrderStatus.RECEIVED, 1,
                new Arrival(d(4), 18, -2, "傷み"));
    }

    @BeforeEach
    void setUp() {
        ItemInfo rose = new ItemInfo(1L, "バラ", 7, 10, 3, 7L);
        when(catalog.listItemInfos()).thenReturn(List.of(rose));
        when(catalog.listSupplierInfos()).thenReturn(List.of(new SupplierInfo(7L, "花市場")));
        when(catalog.findItemInfo(1L)).thenReturn(Optional.of(rose));
        when(procurement.list()).thenReturn(List.of(ordered(1L, d(3)), ordered(2L, d(9)), received(3L)));
        when(procurement.find(1L)).thenReturn(Optional.of(ordered(1L, d(4))));
        when(procurement.find(3L)).thenReturn(Optional.of(received(3L)));
    }

    @Test
    void 発注一覧は単品名と仕入先名と状態を示す() throws Exception {
        mvc.perform(get("/admin/purchase-orders"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("バラ")))
                .andExpect(content().string(containsString("花市場")))
                .andExpect(content().string(containsString("発注済")))
                .andExpect(content().string(containsString("入荷済")));
    }

    @Test
    void 単品の選択肢に_購入単位とリードタイムと最短の入荷予定日を添える() throws Exception {
        // 今日は 2026-06-04、リードタイム 3 日なので、最短は 2026-06-07
        mvc.perform(get("/admin/purchase-orders"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "バラ（花市場）購入単位 10・リードタイム 3 日・最短の入荷予定日 2026-06-07")));
    }

    @Test
    void 入荷予定日を過ぎた発注は文字で示し_入荷済には入荷の導線を出さない() throws Exception {
        mvc.perform(get("/admin/purchase-orders"))
                .andExpect(content().string(containsString("入荷予定日を過ぎています")))
                .andExpect(content().string(containsString("/admin/purchase-orders/1/arrival")))
                .andExpect(content().string(containsString("/admin/purchase-orders/2/arrival")))
                .andExpect(content().string(not(containsString("/admin/purchase-orders/3/arrival"))));
    }

    @Test
    void 発注を登録すると_仕入先に伝える内容を一覧で示す() throws Exception {
        when(procurement.place(1L, 7L, 20, d(9))).thenReturn(ordered(5L, d(9)));

        mvc.perform(post("/admin/purchase-orders")
                        .param("itemId", "1").param("quantity", "20").param("expectedDate", "2026-06-09"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/purchase-orders"))
                .andExpect(flash().attribute("message", containsString("花市場")))
                .andExpect(flash().attribute("message", containsString("バラ")))
                .andExpect(flash().attribute("message", containsString("20")))
                .andExpect(flash().attribute("message", containsString("2026-06-09")));
        verify(procurement).place(1L, 7L, 20, d(9));
    }

    @Test
    void 条件を満たさない発注は_入力を保持して誤りを示す() throws Exception {
        when(procurement.place(anyLong(), anyLong(), anyInt(), any()))
                .thenThrow(new DomainViolation("quantity", "購入単位（10）の倍数で入力してください"));

        mvc.perform(post("/admin/purchase-orders")
                        .param("itemId", "1").param("quantity", "25").param("expectedDate", "2026-06-09"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("購入単位（10）の倍数で入力してください")))
                .andExpect(content().string(containsString("value=\"25\"")))
                .andExpect(content().string(containsString("value=\"2026-06-09\"")));
    }

    @Test
    void 最短の入荷予定日は誤りの文言に含まれる() throws Exception {
        when(procurement.place(anyLong(), anyLong(), anyInt(), any()))
                .thenThrow(new DomainViolation("expectedDate", "入荷予定日は 2026-06-07 以降にしてください"));

        mvc.perform(post("/admin/purchase-orders")
                        .param("itemId", "1").param("quantity", "20").param("expectedDate", "2026-06-05"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("2026-06-07")));
    }

    @Test
    void 単品を選んでいなければ誤りを示し_登録しない() throws Exception {
        mvc.perform(post("/admin/purchase-orders")
                        .param("itemId", "").param("quantity", "20").param("expectedDate", "2026-06-09"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("単品を選択")));
        verify(procurement, never()).place(anyLong(), anyLong(), anyInt(), any());
    }

    @Test
    void 数量と日付の形式が誤りなら誤りを示し_登録しない() throws Exception {
        mvc.perform(post("/admin/purchase-orders")
                        .param("itemId", "1").param("quantity", "abc").param("expectedDate", "あした"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("数量")))
                .andExpect(content().string(containsString("入荷予定日")));
        verify(procurement, never()).place(anyLong(), anyLong(), anyInt(), any());
    }

    @Test
    void 入荷の登録画面は受取数量の初期値を発注の数量にする() throws Exception {
        mvc.perform(get("/admin/purchase-orders/1/arrival"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"20\"")))
                .andExpect(content().string(containsString("value=\"2026-06-04\"")))
                .andExpect(content().string(containsString("バラ")));
    }

    @Test
    void 入荷を登録すると_受取数量と差異を示して一覧へ戻る() throws Exception {
        when(procurement.receive(1L, d(4), 18, "傷み")).thenReturn(received(3L));

        mvc.perform(post("/admin/purchase-orders/1/arrival")
                        .param("arrivalDate", "2026-06-04").param("quantity", "18").param("note", "傷み"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/purchase-orders"))
                .andExpect(flash().attribute("message", containsString("受取数量 18")))
                .andExpect(flash().attribute("message", containsString("差異 -2")));
        verify(procurement).receive(1L, d(4), 18, "傷み");
    }

    @Test
    void 受取数量が0なら_入力を保持して誤りを示す() throws Exception {
        doThrow(new DomainViolation("quantity", "受取数量は 1 以上で入力してください"))
                .when(procurement).receive(eq(1L), any(), eq(0), any());

        mvc.perform(post("/admin/purchase-orders/1/arrival")
                        .param("arrivalDate", "2026-06-04").param("quantity", "0").param("note", "欠品"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("受取数量は 1 以上で入力してください")))
                .andExpect(content().string(containsString("value=\"欠品\"")));
    }

    @Test
    void すでに入荷済の発注の入荷画面は_一覧へ戻して理由を示す() throws Exception {
        mvc.perform(get("/admin/purchase-orders/3/arrival"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/purchase-orders"))
                .andExpect(flash().attribute("error", containsString("入荷済")));
    }

    @Test
    void 存在しない発注の入荷画面は見つからない() throws Exception {
        when(procurement.find(99L)).thenReturn(Optional.empty());

        mvc.perform(get("/admin/purchase-orders/99/arrival")).andExpect(status().isNotFound());
    }
}
