package com.example.bouquet.acceptance.datechange;

import com.example.bouquet.acceptance.AcceptanceActors;
import com.example.bouquet.acceptance.AcceptanceActors.Actor;
import com.example.bouquet.acceptance.AcceptanceClock;
import com.example.bouquet.acceptance.AcceptanceContext;
import com.example.bouquet.account.domain.model.account.Role;
import com.example.bouquet.datechange.application.DateChangeService;
import com.example.bouquet.order.application.OrderService;
import com.example.bouquet.order.application.OrderService.OrderView;
import io.cucumber.java.ja.かつ;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import io.cucumber.java.ja.前提;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 届け日の変更（US-17・US-18）のステップ定義
 *
 * <p>得意先の申込とスタッフの判断は、画面（本物のセキュリティ設定）から通す。結果は、サービスの状態と、描画された画面で確かめる。
 * 準備（受け付け済みの注文）は、注文のステップ定義が契約から作る。業務ロジックは持たない。
 */
public class DateChangeSteps {

    @Autowired
    AcceptanceActors actors;
    @Autowired
    AcceptanceContext ctx;
    @Autowired
    AcceptanceClock clock;
    @Autowired
    OrderService orders;
    @Autowired
    DateChangeService changes;
    @Autowired
    com.example.bouquet.stock.application.StockService stock;
    @Autowired
    JdbcTemplate jdbc;

    private MvcResult result;
    /** 得意先の氏名 → 直近の申込の ID。 */
    private final Map<String, Long> requestIds = new HashMap<>();
    /** 得意先の氏名 → 申込の前の届け日。 */
    private final Map<String, LocalDate> originalDeliveries = new HashMap<>();
    private String subject;

    // ---- 利用者 ----

    private Actor customer(String name) throws Exception {
        Actor actor = actors.has(name) ? actors.actor(name) : actors.registerCustomer(name, false);
        if (actor.secret == null) {
            actors.enrollInPast(actor);
        }
        if (!actors.isAuthenticated(actor)) {
            actors.fullLogin(actor);
        }
        return actor;
    }

    private Actor staff() throws Exception {
        Actor actor = actors.has("受注スタッフ") ? actors.actor("受注スタッフ")
                : actors.registerStaff("受注スタッフ", Role.ORDER_STAFF);
        if (!actors.isAuthenticated(actor)) {
            actors.fullLogin(actor);
        }
        return actor;
    }

    private OrderView orderOf(String customerName) {
        return orders.listAll().stream().filter(o -> o.customerName().equals(customerName)).findFirst()
                .orElseThrow(() -> new IllegalStateException("得意先「" + customerName + "」の受注がありません"));
    }

    private long requestIdOf(String customerName) {
        Long id = requestIds.get(customerName);
        if (id == null) {
            throw new IllegalStateException("「" + customerName + "」の申込がありません");
        }
        return id;
    }

    private String page() throws Exception {
        return result.getResponse().getContentAsString();
    }

    // ---- 前提 ----

    @前提("^「([^」]*)」の受注は、すでに届け日が 3 回変更されている$")
    public void 三回変更されている(String name) {
        jdbc.update("UPDATE ord_order SET change_count = 3 WHERE order_id = ?", orderOf(name).orderId());
    }

    @前提("^「([^」]*)」の届け日 (\\S+) の受注が出荷済になっている$")
    public void 受注が出荷済になっている(String name, String delivery) {
        OrderView target = orders.listAll().stream().filter(o -> o.customerName().equals(name)
                && o.deliveryDate().equals(LocalDate.parse(delivery))).findFirst().orElseThrow();
        Instant before = clock.instant();
        clock.setToday(target.shipDate());
        try {
            orders.markShipped(target.orderId());
        } finally {
            clock.setInstant(before);
        }
    }

    @前提("^「([^」]*)」が自分の受注の届け日を (\\S+) に変更するよう申し込んでいる$")
    public void 申し込んでいる(String name, String newDelivery) throws Exception {
        申し込む(name, newDelivery);
        assertThat(result.getResponse().getStatus()).as("前提の申込が受け付けられること").isEqualTo(302);
    }

    @前提("^受注スタッフが(\\S+)の申込を確定している$")
    public void 確定している(String name) throws Exception {
        確定する(name);
    }

    @前提("^受注スタッフが(\\S+)の申込を不可にしている$")
    public void 不可にしている(String name) throws Exception {
        不可にする(name);
    }

    // ---- 操作：得意先 ----

    @もし("^「([^」]*)」が自分の受注の届け日を (\\S+) に変更するよう申し込む$")
    public void 申し込む(String name, String newDelivery) throws Exception {
        subject = name;
        OrderView order = orderOf(name);
        originalDeliveries.putIfAbsent(name, order.deliveryDate());
        result = actors.send(customer(name), "/shop/orders/" + order.orderId() + "/date-change", true,
                "deliveryDate", newDelivery);
        changes.openRequests().stream().filter(r -> r.customerName().equals(name)).findFirst()
                .ifPresent(r -> requestIds.put(name, r.requestId()));
    }

    @もし("^「([^」]*)」が「([^」]*)」の受注の届け日を (\\S+) に変更するよう申し込む$")
    public void 他人の受注に申し込む(String who, String owner, String newDelivery) throws Exception {
        result = actors.send(customer(who), "/shop/orders/" + orderOf(owner).orderId() + "/date-change", true,
                "deliveryDate", newDelivery);
    }

    @もし("^「([^」]*)」が届け日を入力せずに、自分の受注の届け日の変更を申し込む$")
    public void 届け日を入力せずに申し込む(String name) throws Exception {
        subject = name;
        result = actors.send(customer(name), "/shop/orders/" + orderOf(name).orderId() + "/date-change", true,
                "deliveryDate", "");
    }

    // ---- 操作：スタッフ ----

    @もし("^受注スタッフが(\\S+)の申込を確定する$")
    public void 確定する(String name) throws Exception {
        subject = name;
        result = actors.send(staff(), "/admin/date-change-requests/" + requestIdOf(name) + "/confirm", true);
    }

    @もし("^受注スタッフが(\\S+)の申込を不可にする$")
    public void 不可にする(String name) throws Exception {
        subject = name;
        result = actors.send(staff(), "/admin/date-change-requests/" + requestIdOf(name) + "/reject", true);
    }

    @もし("^受注スタッフが(\\S+)の申込の判断の画面を開く$")
    public void 判断の画面を開く(String name) throws Exception {
        subject = name;
        result = actors.open(staff(), "/admin/date-change-requests/" + requestIdOf(name));
    }

    @もし("受注スタッフが申込の一覧を開く")
    public void 申込の一覧を開く() throws Exception {
        result = actors.open(staff(), "/admin/date-change-requests");
    }

    // ---- 結果：申込（US-17） ----

    @ならば("申し込みが受け付けられ、受注スタッフの判断待ちになる")
    public void 受け付けられ判断待ち() {
        assertThat(result.getResponse().getStatus()).isEqualTo(302);
        assertThat(result.getFlashMap().get("message").toString()).contains("申し込みました");
        assertThat(changes.statusOf(orderOf(subject).orderId())).get()
                .satisfies(s -> assertThat(s.open()).isTrue());
    }

    @かつ("^受注の届け日は (\\S+) のままである$")
    public void 届け日のままである(String delivery) {
        assertThat(orderOf(subject).deliveryDate()).isEqualTo(LocalDate.parse(delivery));
    }

    @ならば("これ以上変更できないと示され、申し込みは受け付けられない")
    public void これ以上変更できない() throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(page()).contains("3 回までです");
        assertThat(changes.openRequests()).isEmpty();
    }

    @ならば("^申し込みは受け付けられず、指定できる最短の届け日 (\\S+) が示される$")
    public void 最短の届け日が示される(String earliest) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(page()).contains("届け日が早すぎます").contains(earliest);
        assertThat(changes.openRequests()).isEmpty();
    }

    @ならば("出荷済のため変更できないと示される")
    public void 出荷済のため変更できない() throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(page()).contains("出荷済の受注は、届け日を変更できません");
        assertThat(changes.openRequests()).isEmpty();
    }

    @ならば("出荷日の当日以降は申し込めないと示され、申し込みは受け付けられない")
    public void 出荷日の当日以降は申し込めない() throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(page()).contains("当日以降は、届け日の変更を申し込めません");
        assertThat(changes.openRequests()).isEmpty();
    }

    @ならば("すでに申込中であることが示され、申し込みは受け付けられない")
    public void すでに申込中() throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(page()).contains("すでに届け日の変更が申込中です");
        assertThat(changes.openRequests()).hasSize(1);
    }

    @ならば("届け日の入力が必須であることが示される")
    public void 届け日の入力が必須() throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(page()).contains("届け日は日付（年-月-日）で入力してください");
        assertThat(changes.openRequests()).isEmpty();
    }

    // ---- 結果：画面の表示 ----

    @ならば("^「([^」]*)」の受注の詳細に「変更の申込中」と表示される$")
    public void 詳細に申込中が表示される(String name) throws Exception {
        result = actors.open(customer(name), "/shop/orders/" + orderOf(name).orderId());
        assertThat(page()).contains("変更の申込中");
    }

    @ならば("^「([^」]*)」の受注の詳細に、届け日 (\\S+) と「届け日を変更しました」が表示される$")
    public void 詳細に変更しましたが表示される(String name, String delivery) throws Exception {
        result = actors.open(customer(name), "/shop/orders/" + orderOf(name).orderId());
        assertThat(page()).contains(delivery).contains("届け日を変更しました");
    }

    @かつ("^「([^」]*)」の受注の詳細に、「変更できませんでした」と「元の届け日のままお届けします」が表示される$")
    public void 詳細に変更できませんでしたが表示される(String name) throws Exception {
        result = actors.open(customer(name), "/shop/orders/" + orderOf(name).orderId());
        assertThat(page()).contains("変更できませんでした").contains("元の届け日のままお届けします");
    }

    @ならば("他の得意先の受注は見つからないことが示される")
    public void 他の得意先の受注は見つからない() {
        assertThat(result.getResponse().getStatus()).isEqualTo(404);
        assertThat(changes.openRequests()).isEmpty();
    }

    // ---- 結果：判断（US-18） ----

    @かつ("^「([^」]*)」の受注の確保は、単品「([^」]*)」の出荷日 (\\S+) に (\\d+) ある$")
    public void 確保がある(String name, String item, String shipDate, int quantity) {
        assertThat(reservationOf(name, item)).as("確保").isNotNull()
                .satisfies(r -> {
                    assertThat(r.shipDate()).isEqualTo(LocalDate.parse(shipDate));
                    assertThat(r.quantity()).isEqualTo(quantity);
                });
    }

    @かつ("^「([^」]*)」の受注の確保は、単品「([^」]*)」の出荷日 (\\S+) にはない$")
    public void 確保がない(String name, String item, String shipDate) {
        var r = reservationOf(name, item);
        assertThat(r == null || !r.shipDate().equals(LocalDate.parse(shipDate))).isTrue();
    }

    /** 受注の、単品の確保。その日の確保だけを見る（在庫推移の出庫予定は、過去の確保を初日に繰り込むため使わない）。 */
    private com.example.bouquet.stock.domain.model.reservation.Reservation reservationOf(String name, String item) {
        long orderId = orderOf(name).orderId();
        return stock.stockOf(ctx.itemId(item)).reservations().stream().filter(r -> r.orderId() == orderId)
                .findFirst().orElse(null);
    }


    @ならば("^単品「([^」]*)」の新しい出荷日 (\\S+) の在庫推移が示される$")
    public void 在庫推移が示される(String item, String shipDate) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(page()).contains(item).contains("の在庫推移").contains(shipDate);
    }

    @かつ("その受注の確保を除いた値であることが示される")
    public void 確保を除いた値である() throws Exception {
        assertThat(page()).contains("この受注の確保を除いた値");
    }

    @ならば("^受注の届け日は (\\S+)、出荷日は (\\S+)、届け日の変更回数は (\\d+) 回である$")
    public void 受注の状態(String delivery, String shipDate, int count) {
        OrderView order = orderOf(subject);
        assertThat(order.deliveryDate()).isEqualTo(LocalDate.parse(delivery));
        assertThat(order.shipDate()).isEqualTo(LocalDate.parse(shipDate));
        assertThat(order.changeCount()).isEqualTo(count);
    }

    @ならば("足りない単品が示され、受注は変更されず、申込は不可になる")
    public void 足りず不可になる() {
        assertThat(result.getResponse().getStatus()).isEqualTo(302);
        assertThat(result.getFlashMap().get("error").toString()).contains("バラ").contains("足りない");
        OrderView order = orderOf(subject);
        assertThat(order.deliveryDate()).isEqualTo(originalDeliveries.get(subject));
        assertThat(order.changeCount()).isZero();
        assertThat(changes.statusOf(order.orderId())).get()
                .satisfies(s -> assertThat(s.statusLabel()).isEqualTo("不可"));
    }

    @ならば("^すでに判断済みであることが示され、受注の届け日は (\\S+) のままである$")
    public void すでに判断済み(String delivery) {
        assertThat(result.getFlashMap().get("error").toString()).contains("すでに判断済み");
        assertThat(orderOf(subject).deliveryDate()).isEqualTo(LocalDate.parse(delivery));
    }

    @ならば("^(\\S+)の申込は期限切れとして不可で閉じられ、受注の届け日は (\\S+) のままである$")
    public void 期限切れで閉じられる(String name, String delivery) {
        OrderView order = orderOf(name);
        assertThat(order.deliveryDate()).isEqualTo(LocalDate.parse(delivery));
        assertThat(order.changeCount()).isZero();
        assertThat(changes.statusOf(order.orderId())).get()
                .satisfies(s -> assertThat(s.statusLabel()).isEqualTo("不可"));
        assertThat(changes.openRequests()).isEmpty();
    }

    @ならば("出荷日の当日以降のため確定できなかったと示される")
    public void 期限切れで確定できない() {
        assertThat(result.getResponse().getStatus()).isEqualTo(302);
        assertThat(result.getFlashMap().get("error").toString()).contains("出荷日の当日以降");
    }

    @ならば("^「([^」]*)」の受注の詳細に、「届け日の変更の受付を終了しました」が表示され、「申込中です」は表示されない$")
    public void 詳細に受付終了が表示される(String name) throws Exception {
        result = actors.open(customer(name), "/shop/orders/" + orderOf(name).orderId());
        assertThat(page()).contains("届け日の変更の受付を終了しました").doesNotContain("申込中です");
    }
}
