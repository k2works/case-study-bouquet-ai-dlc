package com.example.bouquet.acceptance.stock;

import com.example.bouquet.acceptance.AcceptanceClock;
import com.example.bouquet.acceptance.AcceptanceContext;
import com.example.bouquet.acceptance.AcceptanceFixtures;
import com.example.bouquet.stock.application.StockService;
import com.example.bouquet.stock.application.StockService.Outcome;
import com.example.bouquet.stock.application.StockService.ReservationLine;
import com.example.bouquet.stock.domain.model.disposal.DisposalReason;
import com.example.bouquet.stock.domain.model.lot.Lot;
import com.example.bouquet.stock.domain.model.simulation.DayProjection;
import com.example.bouquet.stock.domain.model.simulation.Projection;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.ja.かつ;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import io.cucumber.java.ja.前提;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 在庫（確保の判定・在庫推移・廃棄）の受入テストのステップ定義
 *
 * <p>ステップは薄く保つ。画面（MockMvc）または在庫の契約に入力を送り、結果と在庫の状態を確かめる。業務ロジックは持たない。
 * 確保の判定（ADR-0003 の例）は、画面なしで契約を直接呼ぶ。
 */
public class StockSteps {

    @Autowired
    StockService stock;
    @Autowired
    AcceptanceContext ctx;
    @Autowired
    AcceptanceFixtures fixtures;
    @Autowired
    AcceptanceClock clock;

    // ---- 前提：単品 ----

    @前提("^単品「([^」]*)」の品質維持日数は (\\d+) である$")
    public void 品質維持日数を指定した単品(String name, int shelfLifeDays) {
        fixtures.registerItem(name, shelfLifeDays, 10, 2, AcceptanceFixtures.DEFAULT_SUPPLIER);
    }

    @前提("^単品「([^」]*)」（品質維持日数 (\\d+)）が登録されている$")
    public void 品質維持日数つきで登録されている(String name, int shelfLifeDays) {
        fixtures.registerItem(name, shelfLifeDays, 10, 2, AcceptanceFixtures.DEFAULT_SUPPLIER);
    }

    @前提("^単品「([^」]*)」に在庫がない$")
    public void 在庫がない(String name) {
        if (!ctx.hasItem(name)) {
            fixtures.registerItem(name, 3, 10, 2, AcceptanceFixtures.DEFAULT_SUPPLIER);
        }
        ctx.itemId(name);
    }

    @前提("^単品「([^」]*)」（品質維持日数 (\\d+)）に、入荷日 (\\S+)、数量 (\\d+) のロットがある$")
    public void 品質維持日数つきの単品にロットがある(String name, int shelfLifeDays, String arrival, int quantity) {
        fixtures.registerItem(name, shelfLifeDays, 10, 2, AcceptanceFixtures.DEFAULT_SUPPLIER);
        ロットがある(name, arrival, quantity);
    }

    // ---- 前提：在庫 ----

    @前提("^単品「([^」]*)」に、入荷日 (\\S+)、数量 (\\d+) のロットがある$")
    public void ロットがある(String name, String arrival, int quantity) {
        stock.receive(ctx.nextSyntheticPurchaseOrderId(), ctx.itemId(name), LocalDate.parse(arrival), quantity);
    }

    @前提("^単品「([^」]*)」に、入荷予定日 (\\S+)、数量 (\\d+) の入荷予定がある$")
    public void 入荷予定がある(String name, String expected, int quantity) {
        stock.registerExpectedArrival(ctx.nextSyntheticPurchaseOrderId(), ctx.itemId(name),
                LocalDate.parse(expected), quantity);
    }

    @前提("^出荷日 (\\S+) に数量 (\\d+) の確保がある$")
    public void 確保がある(String shipDate, int quantity) {
        受注の確保がある(ctx.nextOrderId(), shipDate, quantity);
    }

    @前提("^受注 (\\d+) の出荷日 (\\S+) に数量 (\\d+) の確保がある$")
    public void 受注の確保がある(long orderId, String shipDate, int quantity) {
        Outcome outcome = stock.reserve(orderId, LocalDate.parse(shipDate),
                List.of(new ReservationLine(ctx.currentItemId(), quantity)));
        assertThat(outcome).as("前提の確保が受け入れられること").isInstanceOf(Outcome.Accepted.class);
    }

    @前提("^単品「([^」]*)」の出荷日 (\\S+) に数量 (\\d+) の確保がある$")
    public void 単品の確保がある(String name, String shipDate, int quantity) {
        ctx.itemId(name);
        確保がある(shipDate, quantity);
    }

    @前提("^単品「([^」]*)」に、(\\d+) 日の間に (\\d+) のロットと (\\d+) の確保がある$")
    public void 多数のロットと確保がある(String name, int days, int lots, int reservations) {
        LocalDate start = fixtures.today();
        long itemId = ctx.itemId(name);
        for (int i = 0; i < lots; i++) {
            stock.receive(ctx.nextSyntheticPurchaseOrderId(), itemId, start.plusDays(i % days), 100);
        }
        for (int i = 0; i < reservations; i++) {
            Outcome outcome = stock.reserve(ctx.nextOrderId(), start.plusDays(i % days),
                    List.of(new ReservationLine(itemId, 1)));
            assertThat(outcome).isInstanceOf(Outcome.Accepted.class);
        }
    }

    // ---- 確保の判定（契約を直接呼ぶ） ----

    @もし("^出荷日 (\\S+) に数量 (\\d+) の確保を要求する$")
    public void 確保を要求する(String shipDate, int quantity) {
        long itemId = ctx.currentItemId();
        ctx.mark("reservations", stock.stockOf(itemId).reservations().size());
        ctx.outcome(stock.reserve(ctx.nextOrderId(), LocalDate.parse(shipDate),
                List.of(new ReservationLine(itemId, quantity))));
    }

    @もし("^出荷日 (\\S+) に、単品「([^」]*)」を (\\d+)、単品「([^」]*)」を (\\d+) 確保することを要求する$")
    public void 複数の単品の確保を要求する(String shipDate, String first, int firstQuantity, String second,
                               int secondQuantity) {
        long firstId = ctx.itemId(first);
        long secondId = ctx.itemId(second);
        ctx.mark("reservations:" + first, stock.stockOf(firstId).reservations().size());
        ctx.mark("reservations:" + second, stock.stockOf(secondId).reservations().size());
        ctx.outcome(stock.reserve(ctx.nextOrderId(), LocalDate.parse(shipDate),
                List.of(new ReservationLine(firstId, firstQuantity), new ReservationLine(secondId, secondQuantity))));
    }

    @ならば("^確保は (可|否) になる$")
    public void 確保の結果(String expected) {
        assertThat(ctx.outcome() instanceof Outcome.Accepted).isEqualTo("可".equals(expected));
    }

    @かつ("既存の確保は変わらない")
    public void 既存の確保は変わらない() {
        assertThat(stock.stockOf(ctx.currentItemId()).reservations()).hasSize((int) ctx.marked("reservations"));
    }

    @かつ("^単品「([^」]*)」の確保は増えない$")
    public void 確保は増えない(String name) {
        assertThat(stock.stockOf(ctx.itemId(name)).reservations())
                .hasSize((int) ctx.marked("reservations:" + name));
    }

    @もし("^受注 (\\d+) の確保を出荷日 (\\S+) に移す$")
    public void 確保を移す(long orderId, String newShipDate) {
        ctx.outcome(stock.move(orderId, LocalDate.parse(newShipDate), List.of(ctx.currentItemId())));
    }

    @ならば("^移動は (可|否) になる$")
    public void 移動の結果(String expected) {
        assertThat(ctx.outcome() instanceof Outcome.Accepted).isEqualTo("可".equals(expected));
    }

    @かつ("^受注 (\\d+) の確保は出荷日 (\\S+) になる$")
    public void 確保の出荷日(long orderId, String shipDate) {
        assertThat(stock.stockOf(ctx.currentItemId()).reservations())
                .anySatisfy(r -> {
                    assertThat(r.orderId()).isEqualTo(orderId);
                    assertThat(r.shipDate()).isEqualTo(LocalDate.parse(shipDate));
                });
    }

    @もし("在庫推移を求める")
    public void 在庫推移を求める() {
        LocalDate today = fixtures.today();
        ctx.projections(List.of(stock.projectionOf(ctx.currentItemId(), today, today.plusDays(29))));
    }

    // ---- 在庫推移の画面 ----

    @もし("^単品「([^」]*)」の在庫推移を、(\\S+) から (\\S+) の期間で開く$")
    public void 期間を指定して開く(String name, String from, String to) throws Exception {
        fixtures.open("/admin/stock/" + ctx.itemId(name), "from", from, "to", to);
    }

    @もし("^単品「([^」]*)」の在庫推移を開く$")
    public void 既定の期間で開く(String name) throws Exception {
        fixtures.open("/admin/stock/" + ctx.itemId(name));
    }

    @もし("^単品「([^」]*)」の在庫推移を、(\\d+) 日の期間で開く$")
    public void 日数の期間で開く(String name, int days) throws Exception {
        String path = "/admin/stock/" + ctx.itemId(name);
        fixtures.open(path); // 初回の準備（テンプレートの読み込みなど）を測定から外す
        LocalDate from = fixtures.today();
        fixtures.open(path, "from", from.toString(), "to", from.plusDays(days - 1L).toString());
    }

    @もし("単品を指定せずに在庫推移を開く")
    public void 単品を指定せずに開く() throws Exception {
        fixtures.open("/admin/stock");
    }

    @ならば("日別の在庫予定数は次のとおり表示される")
    public void 日別の表示(DataTable table) {
        Projection projection = ctx.projections().getFirst().projection();
        for (Map<String, String> row : table.asMaps()) {
            DayProjection day = projection.day(LocalDate.parse(row.get("日付")));
            assertThat(day.projectedQuantity()).as(row.get("日付") + " の在庫予定数")
                    .isEqualTo(Integer.parseInt(row.get("在庫予定数")));
            assertThat(day.arrivalQuantity()).as(row.get("日付") + " の入荷予定")
                    .isEqualTo(Integer.parseInt(row.get("入荷予定")));
            assertThat(day.reservedQuantity()).as(row.get("日付") + " の出庫予定")
                    .isEqualTo(Integer.parseInt(row.get("出庫予定")));
            assertThat(day.expiringQuantity()).as(row.get("日付") + " の廃棄予定")
                    .isEqualTo(Integer.parseInt(row.get("廃棄予定")));
        }
    }

    @ならば("すべての日の在庫予定数は 0 として表示される")
    public void すべて0() {
        assertThat(ctx.projections().getFirst().projection().days()).isNotEmpty()
                .allSatisfy(day -> assertThat(day.projectedQuantity()).isZero());
    }

    @ならば("^単品「([^」]*)」と単品「([^」]*)」が表示される$")
    public void 単品が表示される(String first, String second) {
        assertThat(ctx.projections()).extracting(p -> p.itemName()).contains(first, second);
    }

    @もし("^単品「([^」]*)」の出荷日 (\\S+) に数量 (\\d+) を確保する$")
    public void 単品の確保を登録する(String name, String shipDate, int quantity) {
        Outcome outcome = stock.reserve(ctx.nextOrderId(), LocalDate.parse(shipDate),
                List.of(new ReservationLine(ctx.itemId(name), quantity)));
        assertThat(outcome).isInstanceOf(Outcome.Accepted.class);
    }

    @ならば("^(\\S+) の出庫予定は (\\d+) と表示される$")
    public void 出庫予定の表示(String date, int quantity) {
        assertThat(day(date).reservedQuantity()).isEqualTo(quantity);
    }

    @ならば("^(\\d{4}-\\d{2}-\\d{2}) の在庫予定数は (\\d+) である$")
    public void 在庫予定数(String date, int quantity) {
        assertThat(day(date).projectedQuantity()).isEqualTo(quantity);
    }

    @ならば("^(\\d{4}-\\d{2}-\\d{2}) の廃棄予定は (\\d+) である$")
    public void 廃棄予定(String date, int quantity) {
        assertThat(day(date).expiringQuantity()).isEqualTo(quantity);
    }

    @ならば("^(\\d{4}-\\d{2}-\\d{2}) の入荷予定は (\\d+) である$")
    public void 入荷予定(String date, int quantity) {
        assertThat(day(date).arrivalQuantity()).isEqualTo(quantity);
    }

    @ならば("^単品「([^」]*)」の在庫推移で (\\S+) の入荷予定は (\\d+) と表示される$")
    public void 在庫推移で入荷予定(String name, String date, int quantity) throws Exception {
        fixtures.open("/admin/stock/" + ctx.itemId(name));
        assertThat(day(date).arrivalQuantity()).isEqualTo(quantity);
    }

    @ならば("^単品「([^」]*)」の在庫推移で (\\S+) は不足として現れる$")
    public void 不足として現れる(String name, String date) throws Exception {
        fixtures.open("/admin/stock/" + ctx.itemId(name));
        assertThat(ctx.projections().getFirst().projection().shortageDates()).contains(LocalDate.parse(date));
        assertThat(fixtures.content()).contains("不足");
    }

    @ならば("^(\\S+) の行は不足として強調される$")
    public void 不足として強調される(String date) throws Exception {
        String row = rowOf(date);
        assertThat(row).contains("shortage").contains("▲ 不足");
    }

    @ならば("^(\\S+) の行は廃棄予定として強調される$")
    public void 廃棄予定として強調される(String date) throws Exception {
        String row = rowOf(date);
        assertThat(row).contains("expiring").contains("● 廃棄予定");
    }

    @ならば("どの行も強調されない")
    public void どの行も強調されない() throws Exception {
        assertThat(fixtures.content()).doesNotContain("class=\"shortage").doesNotContain("class=\"expiring")
                .doesNotContain("▲ 不足").doesNotContain("● 廃棄予定");
    }

    @かつ("^単品「([^」]*)」の最初の不足日は (\\S+) と示される$")
    public void 最初の不足日が示される(String name, String date) throws Exception {
        assertThat(fixtures.content()).contains("最初の不足日: " + date);
    }

    @かつ("^単品「([^」]*)」の廃棄予定の合計は (\\d+) と示される$")
    public void 廃棄予定の合計が示される(String name, int total) throws Exception {
        assertThat(fixtures.content()).contains("廃棄予定の合計: " + total + " 本");
    }

    private String rowOf(String date) throws Exception {
        String html = fixtures.content();
        int at = html.indexOf("<td>" + date + "</td>");
        assertThat(at).as(date + " の行が表示されること").isPositive();
        return html.substring(html.lastIndexOf("<tr", at), html.indexOf("</tr>", at));
    }

    @ならば("^在庫推移は (\\d+) 秒以内に表示される$")
    public void 時間以内に表示される(int seconds) {
        assertThat(ctx.elapsedMillis()).isLessThanOrEqualTo(seconds * 1000L);
    }

    private DayProjection day(String date) {
        return ctx.projections().getFirst().projection().day(LocalDate.parse(date));
    }

    // ---- 廃棄 ----

    @もし("^ロットを選び、数量 (-?\\d+)、理由「([^」]*)」で廃棄を登録する$")
    public void 廃棄を登録する(int quantity, String reasonLabel) {
        submitDisposal(String.valueOf(quantity), reasonName(reasonLabel), "");
    }

    @もし("^ロットを選び、数量 (\\d+)、理由を選ばずに廃棄を登録する$")
    public void 理由を選ばずに登録する(int quantity) {
        submitDisposal(String.valueOf(quantity), "", "");
    }

    @もし("^ロットを選び、数量 (\\d+)、理由「その他」、説明なしで廃棄を登録する$")
    public void 説明なしで登録する(int quantity) {
        submitDisposal(String.valueOf(quantity), DisposalReason.OTHER.name(), "");
    }

    private void submitDisposal(String quantity, String reason, String note) {
        long itemId = ctx.currentItemId();
        ctx.mark("disposals", stock.stockOf(itemId).disposals().size());
        Lot lot = stock.stockOf(itemId).lots().stream().filter(l -> l.quantity() > 0).findFirst().orElseThrow();
        fixtures.submit("/admin/stock/" + itemId + "/disposals",
                "lotId", String.valueOf(lot.id()), "quantity", quantity, "reason", reason, "note", note);
    }

    private static String reasonName(String label) {
        for (DisposalReason reason : DisposalReason.values()) {
            if (reason.label().equals(label)) {
                return reason.name();
            }
        }
        throw new IllegalArgumentException("理由が見つかりません: " + label);
    }

    @ならば("^ロットの残りの数量は (\\d+) (?:になる|のままである)$")
    public void ロットの残り(int quantity) {
        assertThat(stock.stockOf(ctx.currentItemId()).lots().getFirst().quantity()).isEqualTo(quantity);
    }

    @かつ("^廃棄が、ロット・数量 (\\d+)・理由「([^」]*)」・日 (\\S+) で記録される$")
    public void 廃棄の記録(int quantity, String reasonLabel, String date) {
        var stockPlan = stock.stockOf(ctx.currentItemId());
        assertThat(stockPlan.disposals()).hasSize((int) ctx.marked("disposals") + 1);
        var disposal = stockPlan.disposals().getLast();
        assertThat(disposal.lotId()).isEqualTo(stockPlan.lots().getFirst().id());
        assertThat(disposal.quantity()).isEqualTo(quantity);
        assertThat(disposal.reason().name()).isEqualTo(reasonName(reasonLabel));
        assertThat(disposal.disposedDate()).isEqualTo(LocalDate.parse(date));
    }

    @かつ("廃棄が記録される")
    public void 廃棄が記録される() {
        assertThat(stock.stockOf(ctx.currentItemId()).disposals()).hasSize((int) ctx.marked("disposals") + 1);
    }

    @ならば("廃棄は登録されない")
    public void 廃棄は登録されない() {
        assertThat(stock.stockOf(ctx.currentItemId()).disposals()).hasSize((int) ctx.marked("disposals"));
    }

    @ならば("理由が未選択であることが示される")
    public void 理由が未選択() throws Exception {
        assertThat(fixtures.content()).contains("理由を選んでください");
    }

    @ならば("説明が必要であることが示される")
    public void 説明が必要() throws Exception {
        assertThat(fixtures.content()).contains("説明を入力してください");
    }
}
