package com.example.bouquet.acceptance.customer;

import com.example.bouquet.acceptance.AcceptanceActors;
import com.example.bouquet.acceptance.AcceptanceActors.Actor;
import com.example.bouquet.acceptance.AcceptanceContext;
import com.example.bouquet.customer.application.CustomerService;
import com.example.bouquet.customer.application.CustomerService.DestinationView;
import com.example.bouquet.order.application.OrderService;
import com.example.bouquet.order.application.OrderService.OrderView;
import com.example.bouquet.order.application.OrderService.PlaceCommand;
import com.example.bouquet.order.application.OrderService.PlaceResult;
import io.cucumber.java.ja.かつ;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import io.cucumber.java.ja.前提;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 得意先の管理（A-16）・電話注文の得意先の検索と登録（H8）・過去の届け先のコピー（US-15）のステップ定義
 *
 * <p>操作は画面（本物のセキュリティ設定の MockMvc）から行い、結果は描画された画面と契約から確かめる。
 * 準備（登録済みの得意先・受け付け済みの注文）は契約から作る。
 */
public class CustomerManagementSteps {

    private static final String PRODUCT = "バラの花束";

    @Autowired
    AcceptanceActors actors;
    @Autowired
    AcceptanceContext ctx;
    @Autowired
    CustomerService customers;
    @Autowired
    OrderService orders;

    private MvcResult result;

    private String page() throws Exception {
        return result.getResponse().getContentAsString();
    }

    private Actor staff() {
        return actors.actor("受注スタッフ");
    }

    private long customerIdOf(String name) {
        return ctx.hasCustomer(name) ? ctx.customerId(name) : actors.actor(name).customerId;
    }

    // ---- 前提 ----

    @前提("^ログインのない得意先「([^」]*)」（連絡先「([^」]*)」）が登録されている$")
    public void 電話の客が登録されている(String name, String contact) {
        ctx.rememberCustomer(name, customers.registerPhoneCustomer(name, contact));
    }

    @前提("^得意先「([^」]*)」の、届け日 (\\S+)、届け先「([^」]*)」「([^」]*)」「([^」]*)」の注文が受け付けられている$")
    public void 届け先つきの注文が受け付けられている(String name, String delivery, String dest, String address, String phone) {
        place(customerIdOf(name), delivery, dest, address, phone);
    }

    @前提("^「([^」]*)」が商品「([^」]*)」を、届け日 (\\S+)、届け先「([^」]*)」「([^」]*)」「([^」]*)」で注文している$")
    public void 利用者が届け先つきで注文している(String who, String product, String delivery, String dest, String address,
                                      String phone) {
        place(actors.actor(who).customerId, delivery, dest, address, phone);
    }

    private void place(long customerId, String delivery, String dest, String address, String phone) {
        PlaceResult placed = orders.place(new PlaceCommand(customerId, UUID.randomUUID().toString(),
                ctx.productId(PRODUCT), dest, address, phone, LocalDate.parse(delivery), null));
        assertThat(placed).as("前提の注文が受け付けられること").isInstanceOf(PlaceResult.Placed.class);
    }

    // ---- 電話注文: 検索と登録（H8） ----

    @もし("^受注スタッフが電話注文の画面で「([^」]*)」を検索する$")
    public void 電話注文の画面で検索する(String keyword) throws Exception {
        result = actors.open(staff(), "/admin/orders/new?q=" + keyword);
    }

    @ならば("^得意先「([^」]*)」が表示される$")
    public void 得意先が表示される(String name) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(page()).contains(name).doesNotContain("該当する得意先はありません");
    }

    @ならば("該当する得意先がないと示される")
    public void 該当する得意先がない() throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(page()).contains("該当する得意先はありません");
    }

    @もし("^受注スタッフが氏名「([^」]*)」、連絡先「([^」]*)」で電話の客を登録する$")
    public void 電話の客を登録する(String name, String contact) throws Exception {
        result = actors.send(staff(), "/admin/orders/customers", true, "name", name, "contact", contact);
        String location = result.getResponse().getHeader("Location");
        if (location != null && location.contains("customerId=")) {
            ctx.rememberCustomer(name, Long.parseLong(location.substring(location.indexOf("customerId=") + 11)));
        }
    }

    @ならば("^同じ連絡先の得意先「([^」]*)」がすでにいると知らされ、「([^」]*)」は登録されない$")
    public void 同じ連絡先を知らされる(String existing, String attempted) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(page()).contains("同じ連絡先の得意先がすでにいます").contains(existing)
                .contains("この得意先で注文する");
        assertThat(ctx.hasCustomer(attempted)).as("警告のときは、登録されていないこと").isFalse();
    }

    @もし("^受注スタッフが氏名「([^」]*)」、連絡先「([^」]*)」で、同じ連絡先を確認したうえで電話の客を登録する$")
    public void 確認したうえで登録する(String name, String contact) throws Exception {
        result = actors.send(staff(), "/admin/orders/customers", true, "name", name, "contact", contact,
                "confirmed", "true");
        String location = result.getResponse().getHeader("Location");
        assertThat(location).as("登録されて注文の入力へ進むこと").contains("customerId=");
        ctx.rememberCustomer(name, Long.parseLong(location.substring(location.indexOf("customerId=") + 11)));
    }

    @ならば("^得意先「([^」]*)」が登録されている$")
    public void 得意先が登録されている(String name) {
        assertThat(ctx.hasCustomer(name)).isTrue();
    }

    @ならば("電話の客の登録は拒否され、連絡先が必須であることが示される")
    public void 連絡先が必須である() throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(page()).contains("連絡先を入力してください");
    }

    @ならば("電話の客の登録は拒否され、氏名が必須であることが示される")
    public void 氏名が必須である() throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(page()).contains("氏名を入力してください");
    }

    // ---- 得意先の管理（US-16） ----

    @もし("^受注スタッフが得意先の管理で「([^」]*)」を検索し、得意先「([^」]*)」を開く$")
    public void 検索して開く(String keyword, String name) throws Exception {
        MvcResult list = actors.open(staff(), "/admin/customers?q=" + keyword);
        assertThat(list.getResponse().getContentAsString()).contains(name);
        result = actors.open(staff(), "/admin/customers/" + customerIdOf(name));
    }

    @もし("^受注スタッフが得意先の管理で「([^」]*)」を検索する$")
    public void 得意先の管理で検索する(String keyword) throws Exception {
        result = actors.open(staff(), "/admin/customers?q=" + keyword);
    }

    @ならば("^得意先の情報に氏名「([^」]*)」、連絡先「([^」]*)」が表示される$")
    public void 得意先の情報が表示される(String name, String contact) throws Exception {
        // 修正の直後は、詳細へリダイレクトされる。画面に描画された内容を確かめるため、開き直す
        if (result.getResponse().getStatus() == 302) {
            result = actors.open(staff(), result.getResponse().getHeader("Location"));
        }
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(page()).contains("value=\"" + name + "\"").contains("value=\"" + contact + "\"");
    }

    @かつ("^届け先に「([^」]*)」「([^」]*)」「([^」]*)」が表示される$")
    public void 届け先が表示される(String name, String address, String phone) throws Exception {
        assertThat(page()).contains(name).contains(address).contains(phone);
    }

    @かつ("^注文履歴に届け日 (\\S+) の受注が表示される$")
    public void 注文履歴が表示される(String delivery) throws Exception {
        assertThat(page()).contains("注文履歴").contains(delivery).doesNotContain("注文履歴はありません");
    }

    @もし("^受注スタッフが得意先「([^」]*)」の連絡先を「([^」]*)」に修正する$")
    public void 連絡先を修正する(String name, String contact) throws Exception {
        result = actors.send(staff(), "/admin/customers/" + customerIdOf(name), true, "name", name, "contact", contact);
    }

    @もし("^受注スタッフが得意先「([^」]*)」の氏名を「([^」]*)」に修正する$")
    public void 氏名を修正する(String name, String newName) throws Exception {
        result = actors.send(staff(), "/admin/customers/" + customerIdOf(name), true, "name", newName, "contact",
                customers.detail(customerIdOf(name)).orElseThrow().summary().contact());
    }

    @ならば("更新は拒否され、氏名が必須であることが示される")
    public void 更新が拒否される() throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(page()).contains("氏名を入力してください");
    }

    @かつ("^得意先「([^」]*)」の氏名は変わっていない$")
    public void 氏名は変わっていない(String name) {
        assertThat(customers.detail(customerIdOf(name)).orElseThrow().summary().name()).isEqualTo(name);
    }

    @もし("^受注スタッフが得意先「([^」]*)」の届け先「([^」]*)」を削除する$")
    public void 届け先を削除する(String name, String destination) throws Exception {
        long customerId = customerIdOf(name);
        DestinationView target = customers.destinations(customerId).stream()
                .filter(d -> d.name().equals(destination)).findFirst().orElseThrow();
        String path = "/admin/customers/" + customerId + "/destinations/" + target.destinationId() + "/delete";
        MvcResult confirm = actors.open(staff(), path);
        assertThat(confirm.getResponse().getContentAsString()).contains("過去の受注の届け先は変わりません");
        result = actors.send(staff(), path, true);
    }

    @ならば("^得意先「([^」]*)」の届け先は (\\d+) 件になる$")
    public void 届け先の件数(String name, int count) {
        assertThat(customers.destinations(customerIdOf(name))).hasSize(count);
    }

    @かつ("^得意先「([^」]*)」の届け日 (\\S+) の受注に、届け先「([^」]*)」「([^」]*)」「([^」]*)」が残っている$")
    public void 受注の届け先が残っている(String name, String delivery, String dest, String address, String phone) {
        List<OrderView> history = orders.listByCustomer(customerIdOf(name));
        assertThat(history).filteredOn(o -> o.deliveryDate().equals(LocalDate.parse(delivery))).singleElement()
                .satisfies(o -> {
                    assertThat(o.destinationName()).isEqualTo(dest);
                    assertThat(o.destinationAddress()).isEqualTo(address);
                    assertThat(o.destinationPhone()).isEqualTo(phone);
                });
    }

    @もし("仕入スタッフが得意先の管理を開く")
    public void 仕入スタッフが得意先の管理を開く() throws Exception {
        result = actors.open(actors.actor("仕入スタッフ"), "/admin/customers");
    }

    @ならば("得意先の管理は開けない（権限がない）")
    public void 開けない() {
        assertThat(result.getResponse().getStatus()).isEqualTo(403);
    }

    // ---- 過去の届け先のコピー（US-15） ----

    @もし("^「([^」]*)」が注文画面で過去の届け先から選ぶ$")
    public void 注文画面を開く(String who) throws Exception {
        result = actors.open(actors.actor(who), "/shop/products/" + ctx.productId(PRODUCT) + "/order");
    }

    @ならば("^過去の届け先に「([^」]*)」「([^」]*)」が一覧される$")
    public void 届け先が一覧される(String name, String address) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(page()).contains("過去の届け先から選ぶ").contains(name).contains(address);
    }

    @かつ("^一覧から選ぶと、氏名「([^」]*)」、住所「([^」]*)」、電話番号「([^」]*)」が入力されている$")
    public void 選ぶと入力されている(String name, String address, String phone) throws Exception {
        // 描画された「選ぶ」ボタンから、送信先と届け先の ID を取り出して開く（URL を組み立てない）
        String page = page();
        java.util.regex.Matcher button = java.util.regex.Pattern
                .compile("name=\"destinationId\" value=\"(\\d+)\"[^>]*formaction=\"([^\"]*)\"").matcher(page);
        assertThat(button.find()).as("届け先を選ぶボタンが描画されていること").isTrue();
        MvcResult selected = actors.open(actors.actor("ハナ"), button.group(2) + "?destinationId=" + button.group(1));
        String html = selected.getResponse().getContentAsString();
        assertThat(html).contains("value=\"" + name + "\"").contains("value=\"" + address + "\"")
                .contains("value=\"" + phone + "\"");
    }

    @もし("^「([^」]*)」が過去の届け先「([^」]*)」をコピーし、電話番号を「([^」]*)」に変えて、届け日 (\\S+) で注文する$")
    public void コピーして一部を変えて注文する(String who, String destination, String phone, String delivery) throws Exception {
        Actor actor = actors.actor(who);
        DestinationView copied = customers.destinations(actor.customerId).stream()
                .filter(d -> d.name().equals(destination)).findFirst().orElseThrow();
        result = actors.send(actor, "/shop/orders", true, "orderKey", UUID.randomUUID().toString(), "productId",
                Long.toString(ctx.productId(PRODUCT)), "deliveryDate", delivery, "destinationName", copied.name(),
                "destinationAddress", copied.address(), "destinationPhone", phone, "message", "");
        assertThat(result.getResponse().getStatus()).as("注文が受け付けられてリダイレクトされること").isEqualTo(302);
    }

    @ならば("^「([^」]*)」の届け先は、「([^」]*)」の電話番号「([^」]*)」と「([^」]*)」の (\\d+) 件になる$")
    public void 届け先が増える(String who, String name, String phone1, String phone2, int count) {
        List<DestinationView> destinations = customers.destinations(actors.actor(who).customerId);
        assertThat(destinations).hasSize(count);
        assertThat(destinations).extracting(DestinationView::phone).containsExactlyInAnyOrder(phone1, phone2);
        assertThat(destinations).extracting(DestinationView::name).containsOnly(name);
    }

    @もし("^「([^」]*)」が「([^」]*)」の過去の届け先の ID を指定して注文画面を開く$")
    public void 他人の届け先のIDを指定して開く(String who, String owner) throws Exception {
        long foreignId = customers.destinations(actors.actor(owner).customerId).get(0).destinationId();
        result = actors.open(actors.actor(who),
                "/shop/products/" + ctx.productId(PRODUCT) + "/order?destinationId=" + foreignId);
    }

    @ならば("^注文画面に「([^」]*)」「([^」]*)」は入力されていない$")
    public void 入力されていない(String name, String address) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(page()).doesNotContain(name).doesNotContain(address);
    }

    @ならば("コピーできる届け先がないと示される")
    public void コピーできる届け先がない() throws Exception {
        assertThat(page()).contains("保存された届け先はまだありません");
    }

    @かつ("^過去の届け先に「([^」]*)」は表示されない$")
    public void 届け先は表示されない(String name) throws Exception {
        assertThat(page()).doesNotContain(name);
    }

}
