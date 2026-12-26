package com.example.bouquet.acceptance.order;

import com.example.bouquet.acceptance.AcceptanceActors;
import com.example.bouquet.acceptance.AcceptanceActors.Actor;
import com.example.bouquet.acceptance.AcceptanceContext;
import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.domain.model.item.ItemId;
import com.example.bouquet.catalog.domain.model.product.CompositionLine;
import com.example.bouquet.order.application.OrderService;
import com.example.bouquet.order.application.OrderService.OrderView;
import com.example.bouquet.order.application.OrderService.PlaceCommand;
import com.example.bouquet.order.domain.model.order.OrderingWindow;
import com.example.bouquet.stock.application.StockService;
import io.cucumber.java.ja.かつ;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import io.cucumber.java.ja.前提;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 注文・受注のステップ定義
 *
 * <p>得意先の注文と電話注文は、画面（本物のセキュリティ設定）から通す。準備（受け付け済みの注文）は契約から作る。
 */
public class OrderSteps {

    private static final String ADDRESS = "東京都千代田区 1-1";
    private static final String PHONE = "03-0000-0000";
    private static final String RECIPIENT = "山田花子";

    @Autowired
    AcceptanceActors actors;
    @Autowired
    AcceptanceContext ctx;
    @Autowired
    CatalogService catalog;
    @Autowired
    OrderService orders;
    @Autowired
    StockService stock;
    @Autowired
    OrderingWindow window;
    @Autowired
    com.example.bouquet.acceptance.AcceptanceClock clock;

    private MvcResult result;
    private List<MvcResult> concurrent = List.of();
    private long otherCustomersOrderId;

    // ---- 前提 ----

    @前提("^注文の受付の締め時刻は (\\d{2}:\\d{2}) である$")
    public void 締め時刻(String time) {
        assertThat(window.cutoff()).isEqualTo(LocalTime.parse(time));
    }

    @前提("^商品「([^」]*)」（価格 (\\d+)）が、単品「([^」]*)」(\\d+) 本で構成されて登録されている$")
    public void 商品が登録されている(String name, int price, String itemName, int quantity) {
        long id = catalog.registerProduct(name, price,
                List.of(new CompositionLine(new ItemId(ctx.itemId(itemName)), quantity))).id().value();
        ctx.rememberProduct(name, id);
    }

    @前提("^届け日 (\\S+) と (\\S+) の注文が受け付けられている$")
    public void 二つの注文が受け付けられている(String first, String second) {
        place(actors.actor("ハナ"), "バラの花束", first);
        place(actors.actor("ハナ"), "バラの花束", second);
    }

    @前提("^得意先「([^」]*)」の届け日 (\\S+) の注文が受け付けられている$")
    public void 得意先の注文が受け付けられている(String name, String delivery) {
        Actor actor = actors.has(name) ? actors.actor(name) : actors.registerCustomer(name, false);
        otherCustomersOrderId = place(actor, "バラの花束", delivery);
    }

    @前提("^「([^」]*)」の届け日 (\\S+) の注文が受け付けられている$")
    public void 自分の注文が受け付けられている(String name, String delivery) {
        otherCustomersOrderId = place(actors.actor(name), "バラの花束", delivery);
    }

    private long place(Actor actor, String product, String delivery) {
        OrderService.PlaceResult placed = orders.place(new PlaceCommand(actor.customerId, UUID.randomUUID().toString(),
                ctx.productId(product), RECIPIENT, ADDRESS, PHONE, LocalDate.parse(delivery), null));
        assertThat(placed).as("前提の注文が受け付けられること").isInstanceOf(OrderService.PlaceResult.Placed.class);
        return ((OrderService.PlaceResult.Placed) placed).orderId();
    }

    // ---- 絞り込みと詳細（US-08） ----

    @前提("^届け日 (\\S+) の受注が出荷済になっている$")
    public void 受注が出荷済になっている(String delivery) {
        OrderView target = orders.listAll().stream()
                .filter(o -> o.deliveryDate().equals(LocalDate.parse(delivery))).findFirst().orElseThrow();
        java.time.Instant before = clock.instant();
        clock.setToday(target.shipDate());
        try {
            orders.markShipped(target.orderId());
        } finally {
            clock.setInstant(before);
        }
    }

    @もし("^受注スタッフが出荷日 (\\S+) から (\\S+) で受注を絞り込む$")
    public void 出荷日で絞り込む(String from, String to) throws Exception {
        result = actors.open(actors.actor("受注スタッフ"), "/admin/orders?shipFrom=" + from + "&shipTo=" + to);
    }

    @もし("^受注スタッフが届け日 (\\S+) から (\\S+) で受注を絞り込む$")
    public void 届け日で絞り込む(String from, String to) throws Exception {
        result = actors.open(actors.actor("受注スタッフ"), "/admin/orders?deliveryFrom=" + from + "&deliveryTo=" + to);
    }

    @もし("^受注スタッフが状態「([^」]*)」で受注を絞り込む$")
    public void 状態で絞り込む(String label) throws Exception {
        result = actors.open(actors.actor("受注スタッフ"), "/admin/orders?status=" + statusCode(label));
    }

    @もし("^受注スタッフが状態「([^」]*)」で、出荷日 (\\S+) から (\\S+) で受注を絞り込む$")
    public void 状態と出荷日で絞り込む(String label, String from, String to) throws Exception {
        result = actors.open(actors.actor("受注スタッフ"),
                "/admin/orders?status=" + statusCode(label) + "&shipFrom=" + from + "&shipTo=" + to);
    }

    @もし("^受注スタッフが届け日 (\\S+) の受注の詳細を開く$")
    public void 受注の詳細を開く(String delivery) throws Exception {
        long id = orders.listAll().stream().filter(o -> o.deliveryDate().equals(LocalDate.parse(delivery)))
                .findFirst().orElseThrow().orderId();
        result = actors.open(actors.actor("受注スタッフ"), "/admin/orders/" + id);
    }

    @ならば("^受注は届け日 (\\S+) の 1 件だけ表示される$")
    @SuppressWarnings("unchecked")
    public void 受注が1件だけ表示される(String delivery) throws Exception {
        List<OrderView> shown = (List<OrderView>) result.getModelAndView().getModel().get("orders");
        assertThat(shown).extracting(OrderView::deliveryDate).containsExactly(LocalDate.parse(delivery));
        assertThat(result.getResponse().getContentAsString()).contains("1 件");
    }

    @ならば("届け日の期間の誤りが示される")
    public void 届け日の期間の誤りが示される() throws Exception {
        assertThat(result.getResponse().getContentAsString()).contains("届け日の終了は、開始と同じか後の日にしてください");
    }

    @かつ("受注は 1 件も表示されない")
    @SuppressWarnings("unchecked")
    public void 受注は表示されない() throws Exception {
        assertThat((List<OrderView>) result.getModelAndView().getModel().get("orders")).isEmpty();
        assertThat(result.getResponse().getContentAsString()).doesNotContain("該当する受注はありません");
    }

    @ならば("^詳細に、届け日 (\\S+)、出荷日 (\\S+)、状態「([^」]*)」、届け日の変更回数 (\\d+) 回が表示される$")
    public void 詳細が表示される(String delivery, String shipDate, String status, int changes) throws Exception {
        String html = result.getResponse().getContentAsString();
        assertThat(html).contains(delivery).contains(shipDate).contains(status).contains("届け日の変更回数")
                .contains(changes + " 回");
    }

    private static String statusCode(String label) {
        return java.util.Arrays.stream(com.example.bouquet.order.domain.model.order.OrderStatus.values())
                .filter(st -> st.label().equals(label)).findFirst().orElseThrow().name();
    }

    // ---- 操作：得意先の注文 ----

    private MvcResult orderAs(Actor actor, String product, String key, String delivery, String name, String address,
                              String phone, String message) throws Exception {
        return actors.send(actor, "/shop/orders", true, "orderKey", key, "productId",
                Long.toString(ctx.productId(product)), "deliveryDate", delivery, "destinationName", name,
                "destinationAddress", address, "destinationPhone", phone, "message", message);
    }

    @もし("^「([^」]*)」が商品「([^」]*)」を、届け日 (\\S+)、届け先「([^」]*)」「([^」]*)」「([^」]*)」、メッセージ「([^」]*)」で注文する$")
    public void 届け先とメッセージを指定して注文する(String who, String product, String delivery, String name,
                                          String address, String phone, String message) throws Exception {
        result = orderAs(actors.actor(who), product, UUID.randomUUID().toString(), delivery, name, address, phone,
                message);
    }

    @もし("^「([^」]*)」が商品「([^」]*)」を、届け日 (\\S+) で注文する$")
    public void 注文する(String who, String product, String delivery) throws Exception {
        result = orderAs(actors.actor(who), product, UUID.randomUUID().toString(), delivery, RECIPIENT, ADDRESS,
                PHONE, "");
    }

    @もし("^「([^」]*)」が商品「([^」]*)」を、届け日 (\\S+)、届け先の住所を空にして注文する$")
    public void 住所を空にして注文する(String who, String product, String delivery) throws Exception {
        result = orderAs(actors.actor(who), product, UUID.randomUUID().toString(), delivery, RECIPIENT, "", PHONE,
                "");
    }

    @もし("^「([^」]*)」が同じ注文キーで、商品「([^」]*)」の注文の確定を 2 回続けて指示する$")
    public void 二回続けて確定する(String who, String product) throws Exception {
        String key = UUID.randomUUID().toString();
        orderAs(actors.actor(who), product, key, "2026-06-10", RECIPIENT, ADDRESS, PHONE, "");
        result = orderAs(actors.actor(who), product, key, "2026-06-10", RECIPIENT, ADDRESS, PHONE, "");
    }

    @もし("^2 人の得意先が同時に、商品「([^」]*)」を届け日 (\\S+) で注文する$")
    public void 同時に注文する(String product, String delivery) throws Exception {
        List<Actor> customers = new ArrayList<>();
        for (String name : List.of("同時 A", "同時 B")) {
            Actor actor = actors.registerCustomer(name, true);
            actors.fullLogin(actor);
            customers.add(actor);
        }
        // シナリオスコープの部品（actors・ctx）は、別のスレッドからは使えない。必要な値は、先に取り出しておく
        MockMvc mvc = actors.mvc();
        String productId = Long.toString(ctx.productId(product));
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(customers.size());
        try {
            List<Future<MvcResult>> futures = new ArrayList<>();
            for (Actor actor : customers) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return mvc.perform(post("/shop/orders").session(actor.session).with(csrf())
                            .param("orderKey", UUID.randomUUID().toString()).param("productId", productId)
                            .param("deliveryDate", delivery).param("destinationName", RECIPIENT)
                            .param("destinationAddress", ADDRESS).param("destinationPhone", PHONE)
                            .param("message", "")).andReturn();
                }));
            }
            start.countDown();
            List<MvcResult> results = new ArrayList<>();
            for (Future<MvcResult> future : futures) {
                results.add(future.get());
            }
            concurrent = results;
        } finally {
            pool.shutdownNow();
        }
    }

    @もし("^「([^」]*)」が自分の注文の一覧を開く$")
    public void 自分の注文の一覧を開く(String who) throws Exception {
        result = actors.open(actors.actor(who), "/shop/orders");
    }

    @もし("^「([^」]*)」が「([^」]*)」の注文の詳細を開く$")
    public void 他人の注文の詳細を開く(String who, String owner) throws Exception {
        result = actors.open(actors.actor(who), "/shop/orders/" + otherCustomersOrderId);
    }

    // ---- 操作：スタッフ ----

    @もし("受注スタッフが受注一覧を開く")
    public void 受注一覧を開く() throws Exception {
        result = actors.open(actors.actor("受注スタッフ"), "/admin/orders");
    }

    @もし("^受注スタッフが得意先「([^」]*)」の代わりに、商品「([^」]*)」を届け日 (\\S+) で注文する$")
    public void 電話注文する(String customer, String product, String delivery) throws Exception {
        result = actors.send(actors.actor("受注スタッフ"), "/admin/orders", true, "orderKey",
                UUID.randomUUID().toString(), "customerId", Long.toString(customerIdOf(customer)), "productId",
                Long.toString(ctx.productId(product)), "deliveryDate", delivery, "destinationName", RECIPIENT,
                "destinationAddress", ADDRESS, "destinationPhone", PHONE, "message", "");
    }

    /** 得意先の ID。ログインのある得意先は利用者から、ログインのない得意先（電話の客）は覚えた ID から引く。 */
    private long customerIdOf(String name) {
        return ctx.hasCustomer(name) ? ctx.customerId(name) : actors.actor(name).customerId;
    }

    // ---- 結果 ----

    @ならば("^受注が状態「([^」]*)」で (\\d+) 件登録される$")
    public void 受注が登録される(String status, int count) {
        List<OrderView> all = orders.listAll();
        assertThat(all).hasSize(count);
        assertThat(all).allSatisfy(o -> assertThat(o.statusLabel()).isEqualTo(status));
    }

    @ならば("^受注の出荷日は (\\S+) である$")
    public void 出荷日(String shipDate) {
        assertThat(orders.listAll()).singleElement()
                .satisfies(o -> assertThat(o.shipDate()).isEqualTo(LocalDate.parse(shipDate)));
    }

    @ならば("^単品「([^」]*)」の出荷日 (\\S+) の出庫予定は (\\d+) である$")
    public void 出庫予定(String item, String shipDate, int quantity) {
        LocalDate date = LocalDate.parse(shipDate);
        assertThat(stock.projection(ctx.itemId(item), date, date).day(date).reservedQuantity()).isEqualTo(quantity);
    }

    @ならば("住所が必須であることが示される")
    public void 住所が必須である() throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(result.getResponse().getContentAsString()).contains("届け先の住所を入力してください");
    }

    @かつ("受注は登録されない")
    public void 受注は登録されない() {
        assertThat(orders.listAll()).isEmpty();
    }

    @ならば("^受注は 1 件だけ登録される$")
    public void 受注は1件だけ() {
        assertThat(orders.listAll()).hasSize(1);
    }

    @ならば("その届け日では受け付けられないことと、足りない単品が示される")
    public void 受け付けられない理由が示される() throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        String page = result.getResponse().getContentAsString();
        assertThat(page).contains("足りないため").contains("「バラ」");
    }

    @ならば("届け日が早すぎて受け付けられないことが示される")
    public void 届け日が早すぎる() throws Exception {
        assertThat(result.getResponse().getContentAsString()).contains("届け日が早すぎます");
    }

    @ならば("受け付けられるのは 1 件だけである")
    public void 受け付けられるのは1件だけ() {
        long accepted = concurrent.stream().filter(r -> r.getResponse().getStatus() == 302).count();
        assertThat(accepted).isEqualTo(1);
        assertThat(orders.listAll()).hasSize(1);
    }

    @ならば("^受注は届け日 (\\S+)、(\\S+) の順に表示される$")
    @SuppressWarnings("unchecked")
    public void 届け日の昇順に表示される(String first, String second) {
        List<OrderView> shown = (List<OrderView>) result.getModelAndView().getModel().get("orders");
        assertThat(shown).extracting(OrderView::deliveryDate)
                .containsExactly(LocalDate.parse(first), LocalDate.parse(second));
    }

    @ならば("該当なしと示される")
    public void 該当なし() throws Exception {
        assertThat(result.getResponse().getContentAsString()).contains("該当する受注はありません");
    }

    @ならば("見つからないことが示される")
    public void 見つからない() {
        assertThat(result.getResponse().getStatus()).isEqualTo(404);
    }

    @ならば("^自分の注文が (\\d+) 件表示される$")
    @SuppressWarnings("unchecked")
    public void 自分の注文が表示される(int count) {
        assertThat((List<OrderView>) result.getModelAndView().getModel().get("orders")).hasSize(count);
    }

    @かつ("^その受注は得意先「([^」]*)」のものである$")
    public void 得意先のものである(String name) {
        assertThat(orders.listAll()).singleElement()
                .satisfies(o -> assertThat(o.customerName()).isEqualTo(name));
    }
}
