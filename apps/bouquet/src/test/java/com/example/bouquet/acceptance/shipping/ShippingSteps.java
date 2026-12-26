package com.example.bouquet.acceptance.shipping;

import com.example.bouquet.acceptance.AcceptanceActors;
import com.example.bouquet.acceptance.AcceptanceActors.Actor;
import com.example.bouquet.acceptance.AcceptanceContext;
import com.example.bouquet.order.application.OrderService;
import com.example.bouquet.order.application.OrderService.OrderView;
import com.example.bouquet.shipping.application.ShippingService.NeedView;
import com.example.bouquet.shipping.application.ShippingService.ShippingBoard;
import io.cucumber.java.ja.かつ;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import io.cucumber.java.ja.前提;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 出荷のステップ定義
 *
 * <p>出荷一覧と出荷の登録は、画面（本物のセキュリティ設定）から通す。業務ロジックは持たない。
 */
public class ShippingSteps {

    @Autowired
    AcceptanceActors actors;
    @Autowired
    AcceptanceContext ctx;
    @Autowired
    OrderService orders;
    @Autowired
    JdbcTemplate jdbc;

    private MvcResult result;

    /** 「その受注」。受け付け済みの受注が 1 件だけのシナリオで使う。 */
    private long theOrderId() {
        List<OrderView> all = orders.listAll();
        assertThat(all).as("「その受注」は 1 件だけであること").hasSize(1);
        return all.get(0).orderId();
    }

    // ---- 前提 ----

    @前提("^単品「([^」]*)」の実在庫が (\\d+) に減っている$")
    public void 実在庫が減っている(String item, int quantity) {
        assertThat(jdbc.update("UPDATE stk_lot SET quantity = ? WHERE item_id = ?", quantity, ctx.itemId(item)))
                .isEqualTo(1);
    }

    @前提("^フローリストがその受注の出荷を登録している$")
    public void すでに登録している() throws Exception {
        result = register(theOrderId());
        assertThat(result.getFlashMap().get("message")).as("前提の出荷が登録されること").isNotNull();
    }

    // ---- 操作 ----

    private MvcResult register(long orderId) throws Exception {
        return actors.send(actors.actor("フローリスト"), "/admin/shipments/" + orderId, true);
    }

    @もし("^フローリストがその受注の出荷を登録する$")
    public void 出荷を登録する() throws Exception {
        result = register(theOrderId());
    }

    @もし("^フローリストがその受注の出荷を同時に 2 回登録する$")
    public void 同時に登録する() throws Exception {
        long orderId = theOrderId();
        Actor florist = actors.actor("フローリスト");
        // シナリオスコープの部品は別のスレッドからは使えない。必要な値は先に取り出しておく
        MockMvc mvc = actors.mvc();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<MvcResult>> futures = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return mvc.perform(post("/admin/shipments/" + orderId).session(florist.session).with(csrf()))
                            .andReturn();
                }));
            }
            start.countDown();
            for (Future<MvcResult> future : futures) {
                result = future.get();
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @もし("^フローリストが出荷一覧を開く$")
    public void 出荷一覧を開く() throws Exception {
        result = actors.open(actors.actor("フローリスト"), "/admin/shipments");
    }

    @もし("^受注スタッフが出荷一覧を開く$")
    public void 受注スタッフが出荷一覧を開く() throws Exception {
        result = actors.open(actors.actor("受注スタッフ"), "/admin/shipments");
    }

    // ---- 結果：出荷の登録 ----

    private String flash(String name) {
        Object value = result.getFlashMap().get(name);
        assertThat(value).as("画面に「" + name + "」が示されること").isNotNull();
        return value.toString();
    }

    @ならば("出荷が登録されたことが示される")
    public void 登録されたことが示される() {
        assertThat(flash("message")).contains("出荷を登録しました");
    }

    @ならば("出荷日が今日より後なので登録できないことが示される")
    public void 出荷日が後なので登録できない() {
        assertThat(flash("error")).contains("出荷日").contains("今日より後");
    }

    @ならば("^単品「([^」]*)」が足りないことが示される$")
    public void 足りないことが示される(String item) {
        assertThat(flash("error")).contains("「" + item + "」が足りない");
    }

    @ならば("すでに出荷済であることが示される")
    public void すでに出荷済である() {
        assertThat(flash("message")).contains("すでに出荷済");
    }

    @ならば("^受注の状態は「([^」]*)」である$")
    public void 受注の状態(String status) {
        assertThat(orders.listAll()).singleElement()
                .satisfies(o -> assertThat(o.statusLabel()).isEqualTo(status));
    }

    @ならば("^単品「([^」]*)」の実在庫は (\\d+) である$")
    public void 実在庫(String item, int quantity) {
        Integer total = jdbc.queryForObject("SELECT COALESCE(SUM(quantity), 0) FROM stk_lot WHERE item_id = ?",
                Integer.class, ctx.itemId(item));
        assertThat(total).isEqualTo(quantity);
    }

    @かつ("出荷は 1 件だけ登録されている")
    public void 出荷は1件だけ() {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM shp_shipment", Integer.class)).isEqualTo(1);
    }

    @ならば("出荷の画面には入れない")
    public void 画面には入れない() {
        assertThat(result.getResponse().getStatus()).isEqualTo(403);
    }

    // ---- 結果：出荷一覧 ----

    private ShippingBoard board() {
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        return (ShippingBoard) result.getModelAndView().getModel().get("board");
    }

    @ならば("^出荷対象が (\\d+) 件表示される$")
    public void 出荷対象の件数(int count) {
        assertThat(board().due()).hasSize(count);
    }

    @かつ("^単品「([^」]*)」の必要数量は (\\d+) と表示される$")
    public void 必要数量(String item, int required) {
        assertThat(board().needs()).filteredOn(n -> n.itemName().equals(item)).singleElement()
                .extracting(NeedView::required).isEqualTo(required);
    }

    @ならば("^単品「([^」]*)」は不足と示される$")
    public void 不足と示される(String item) {
        assertThat(board().needs()).filteredOn(n -> n.itemName().equals(item)).singleElement()
                .satisfies(n -> assertThat(n.insufficient()).isTrue());
    }

    @ならば("^単品「([^」]*)」は (\\d+) 本不足と画面に示される$")
    public void 不足の本数が画面に示される(String item, int shortfall) throws Exception {
        assertThat(board().needs()).filteredOn(n -> n.itemName().equals(item)).singleElement()
                .satisfies(n -> assertThat(n.shortfall()).isEqualTo(shortfall));
        assertThat(result.getResponse().getContentAsString()).contains("▲ 不足 " + shortfall + " 本");
    }

    @かつ("^不足の影響を受ける受注として (\\d+) 件に印が付く$")
    public void 影響を受ける受注に印が付く(int count) throws Exception {
        assertThat(board().affectedOrderIds()).hasSize(count);
        String html = result.getResponse().getContentAsString();
        assertThat(html.split("▲ 花材が不足", -1).length - 1).isEqualTo(count);
    }

    @ならば("^本日の出荷済は (\\d+) 件と画面に示される$")
    public void 本日の出荷済(int count) throws Exception {
        assertThat(result.getResponse().getContentAsString()).contains("本日の出荷済 " + count + " 件");
    }

    @かつ("^登録のメッセージに届け先「([^」]*)」が添えられる$")
    public void メッセージに届け先が添えられる(String name) {
        assertThat(flash("message")).contains("届け先 " + name);
    }

    @ならば("出荷対象がないことが示される")
    public void 出荷対象がない() throws Exception {
        assertThat(board().due()).isEmpty();
        assertThat(result.getResponse().getContentAsString()).contains("該当する受注はありません");
    }

    @ならば("^出荷漏れとして (\\d+) 件示される$")
    public void 出荷漏れ(int count) {
        assertThat(board().overdue()).hasSize(count);
    }
}
