package com.example.bouquet.acceptance.procurement;

import com.example.bouquet.acceptance.AcceptanceClock;
import com.example.bouquet.acceptance.AcceptanceContext;
import com.example.bouquet.acceptance.AcceptanceFixtures;
import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.procurement.application.ProcurementService;
import com.example.bouquet.procurement.domain.model.DomainViolation;
import com.example.bouquet.procurement.domain.model.purchaseorder.OrderStatus;
import com.example.bouquet.procurement.domain.model.purchaseorder.PurchaseOrder;
import com.example.bouquet.stock.application.StockService;
import io.cucumber.java.ja.かつ;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import io.cucumber.java.ja.前提;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 発注・入荷の受入テストのステップ定義
 *
 * <p>ステップは薄く保つ。画面（MockMvc）に入力を送り、結果の画面と発注・在庫の状態を確かめる。業務ロジックは持たない。
 */
public class ProcurementSteps {

    private static final String NONEXISTENT_ORDER = "987654";

    @Autowired
    ProcurementService procurement;
    @Autowired
    StockService stock;
    @Autowired
    CatalogService catalog;
    @Autowired
    AcceptanceContext ctx;
    @Autowired
    AcceptanceFixtures fixtures;
    @Autowired
    AcceptanceClock clock;
    @Autowired
    JdbcTemplate jdbc;

    // ---- 前提 ----

    @前提("^単品「([^」]*)」（購入単位 (\\d+)、リードタイム (\\d+)、仕入先「([^」]*)」、品質維持日数 (\\d+)）が登録されている$")
    public void 仕入先つきの単品が登録されている(String name, int unit, int leadTime, String supplier, int shelfLife) {
        fixtures.registerItem(name, shelfLife, unit, leadTime, supplier);
    }

    @前提("^単品「([^」]*)」（購入単位 (\\d+)、リードタイム (\\d+)、品質維持日数 (\\d+)）が登録されている$")
    public void 単品が登録されている(String name, int unit, int leadTime, int shelfLife) {
        fixtures.registerItem(name, shelfLife, unit, leadTime, AcceptanceFixtures.DEFAULT_SUPPLIER);
    }

    /** 発注は、発注日 + リードタイム以降にしか入荷予定日を置けない。発注日の時点に今日を戻して登録し、今日を戻す。 */
    @前提("^単品「([^」]*)」の数量 (\\d+)、入荷予定日 (\\S+) の発注が「発注済」で登録されている$")
    public void 発注済の発注が登録されている(String name, int quantity, String expected) {
        long itemId = ctx.itemId(name);
        var item = catalog.findItemInfo(itemId).orElseThrow();
        LocalDate today = fixtures.today();
        LocalDate expectedDate = LocalDate.parse(expected);
        clock.setToday(expectedDate.minusDays(item.leadTimeDays()));
        try {
            ctx.lastPurchaseOrderId(procurement.place(itemId, item.supplierId(), quantity, expectedDate)
                    .id().value());
        } finally {
            clock.setToday(today);
        }
    }

    // ---- 発注 ----

    @もし("^単品「([^」]*)」を数量 (-?\\d+)、入荷予定日 (\\S+) で発注する$")
    public void 発注する(String name, String quantity, String expected) {
        ctx.mark("orders", procurement.list().size());
        fixtures.submit("/admin/purchase-orders", "itemId", String.valueOf(ctx.itemId(name)),
                "quantity", quantity, "expectedDate", expected);
        procurement.list().stream().map(o -> o.id().value()).max(Long::compare).ifPresent(id -> {
            if (procurement.list().size() > ctx.marked("orders")) {
                ctx.lastPurchaseOrderId(id);
            }
        });
    }

    @もし("^単品「([^」]*)」を仕入先「([^」]*)」で発注しようとする$")
    public void 別の仕入先で発注しようとする(String name, String supplier) {
        ctx.mark("orders", procurement.list().size());
        long itemId = ctx.itemId(name);
        var item = catalog.findItemInfo(itemId).orElseThrow();
        ctx.failure(null);
        try {
            procurement.place(itemId, fixtures.supplierId(supplier), item.purchaseUnit() * 2,
                    fixtures.today().plusDays(item.leadTimeDays()));
        } catch (DomainViolation e) {
            ctx.failure(e);
        }
    }

    @ならば("発注は登録されない")
    public void 発注は登録されない() {
        assertThat(procurement.list()).hasSize((int) ctx.marked("orders"));
    }

    @ならば("^発注が「発注済」で登録される$")
    public void 発注が登録される() {
        assertThat(procurement.list()).hasSize((int) ctx.marked("orders") + 1);
        PurchaseOrder order = procurement.find(ctx.lastPurchaseOrderId()).orElseThrow();
        assertThat(order.status()).isEqualTo(OrderStatus.ORDERED);
        assertThat(order.status().label()).isEqualTo("発注済");
    }

    @かつ("購入単位の倍数で入力するよう示される")
    public void 購入単位の倍数で入力するよう示される() throws Exception {
        assertThat(fixtures.content()).contains("購入単位").contains("倍数");
    }

    @かつ("^最短の入荷予定日 (\\S+) が示される$")
    public void 最短の入荷予定日が示される(String date) throws Exception {
        assertThat(fixtures.content()).contains(date);
    }

    @かつ("^仕入先「([^」]*)」に伝える内容として、単品「([^」]*)」、数量 (\\d+)、入荷予定日 (\\S+) が示される$")
    public void 仕入先に伝える内容が示される(String supplier, String item, int quantity, String expected) {
        assertThat(ctx.flashMessage()).contains(supplier).contains(item).contains("数量 " + quantity).contains(expected);
    }

    @もし("時間が経ち、在庫が不足する日がある")
    public void 時間が経つ() {
        ctx.mark("orders", procurement.list().size());
        clock.setToday(fixtures.today().plusDays(7));
    }

    @ならば("発注は自動では登録されない")
    public void 発注は自動では登録されない() {
        assertThat(procurement.list()).hasSize((int) ctx.marked("orders"));
    }

    // ---- 入荷 ----

    @もし("^入荷日 (\\S+)、受取数量 (-?\\d+) で入荷を登録する$")
    public void 入荷を登録する(String date, String quantity) {
        登録する(String.valueOf(ctx.lastPurchaseOrderId()), date, quantity);
    }

    @前提("^入荷日 (\\S+)、受取数量 (-?\\d+) で入荷を登録している$")
    public void 入荷を登録している(String date, String quantity) {
        登録する(String.valueOf(ctx.lastPurchaseOrderId()), date, quantity);
    }

    @もし("^同じ発注に、入荷日 (\\S+)、受取数量 (-?\\d+) で入荷を登録する$")
    public void 同じ発注に入荷を登録する(String date, String quantity) {
        登録する(String.valueOf(ctx.lastPurchaseOrderId()), date, quantity);
    }

    @もし("存在しない発注に入荷を登録しようとする")
    public void 存在しない発注に登録する() {
        登録する(NONEXISTENT_ORDER, fixtures.today().toString(), "20");
    }

    private void 登録する(String orderId, String date, String quantity) {
        ctx.mark("arrivals", jdbc.queryForObject("SELECT COUNT(*) FROM prc_arrival", Long.class));
        if (ctx.currentItem() != null) {
            ctx.mark("lots", stock.stockOf(ctx.currentItemId()).lots().size());
        }
        fixtures.submit("/admin/purchase-orders/" + orderId + "/arrival", "arrivalDate", date,
                "quantity", quantity, "note", "");
    }

    @かつ("在庫への反映が失敗するようにしておく")
    public void 在庫への反映が失敗するようにしておく() {
        // ロットの保存を、DB の制約で必ず失敗させる（後始末で外す）。発注の更新と在庫の更新が同じトランザクションかを確かめる
        jdbc.execute("ALTER TABLE stk_lot ADD CONSTRAINT ck_acceptance_probe CHECK (quantity < 0)");
    }

    @ならば("^発注は「(入荷済|発注済)」(?:になる|のままである)$")
    public void 発注の状態(String label) {
        PurchaseOrder order = procurement.find(ctx.lastPurchaseOrderId()).orElseThrow();
        assertThat(order.status().label()).isEqualTo(label);
    }

    @かつ("^単品「([^」]*)」に、入荷日 (\\S+)、品質維持期限 (\\S+)、数量 (\\d+) のロットができる$")
    public void ロットができる(String name, String arrival, String expiry, int quantity) {
        assertThat(stock.stockOf(ctx.itemId(name)).lots()).anySatisfy(lot -> {
            assertThat(lot.arrivalDate()).isEqualTo(LocalDate.parse(arrival));
            assertThat(lot.expiryDate()).isEqualTo(LocalDate.parse(expiry));
            assertThat(lot.quantity()).isEqualTo(quantity);
        });
    }

    @かつ("^単品「([^」]*)」に、数量 (\\d+) のロットができる$")
    public void 数量のロットができる(String name, int quantity) {
        assertThat(stock.stockOf(ctx.itemId(name)).lots()).anySatisfy(lot -> assertThat(lot.quantity())
                .isEqualTo(quantity));
    }

    @かつ("^入荷に差異 (-?\\d+) が記録される$")
    public void 差異が記録される(int difference) {
        PurchaseOrder order = procurement.find(ctx.lastPurchaseOrderId()).orElseThrow();
        assertThat(order.arrival()).hasValueSatisfying(a -> assertThat(a.difference()).isEqualTo(difference));
    }

    @ならば("入荷は登録されない")
    public void 入荷は登録されない() {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM prc_arrival", Long.class))
                .isEqualTo(ctx.marked("arrivals"));
    }

    @かつ("^単品「([^」]*)」のロットは増えない$")
    public void ロットは増えない(String name) {
        assertThat(stock.stockOf(ctx.itemId(name)).lots()).hasSize((int) ctx.marked("lots"));
    }
}
