package com.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.ordering.screen.OrderingScreen;
import com.bouquet.shared.DeliveryWindow;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HttpBrowser;
import com.bouquet.testing.HttpBrowser.Page;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestShop;
import com.bouquet.web.DisplayText;
import java.util.Arrays;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * U4 の画面（S-02a、S-02b、S-02c、S-03、S-11、取り消しの確認）を、HTTP で確かめます。
 *
 * <p>動くブラウザーでの操作（小窓、キーボード、axe）は、{@code src/e2eTest} にあります。
 */
@Tag("u4")
class OrderScreenTest extends DatabaseTest {

  private static final String STAFF_ORDER = "/staff/orders/00001";
  private static final String CANCEL = "/staff/orders/1/cancel";

  @Autowired private TestAccounts testAccounts;
  @Autowired private TestShop shop;
  @Autowired private OrderingScreen ordering;
  @Autowired private DisplayText text;

  private HttpBrowser clerk() {
    return new HttpBrowser(port).withSession(testAccounts.loggedInStaff(Role.ORDER_CLERK));
  }

  private HttpBrowser customer() {
    return new HttpBrowser(port).withSession(testAccounts.loggedInCustomer());
  }

  private DeliveryWindow windowOf(long bouquetId) {
    SessionToken token = testAccounts.loggedInCustomer("例 窓子", "window@example.com");
    return ((Result.Ok<DeliveryWindow>) ordering.deliveryWindow(token, bouquetId)).value();
  }

  /** 今日が出荷日の受注にします（出荷日は届け日の前日です）。 */
  private void shipToday() {
    jdbc.update(
        "update ordering.customer_order set shipping_date = date '2026-12-21',"
            + " delivery_date = date '2026-12-22'");
  }

  private static String[] withValue(String[] entry, String name, String value) {
    String[] copy = Arrays.copyOf(entry, entry.length);
    for (int i = 0; i < copy.length; i += 2) {
      if (copy[i].equals(name)) {
        copy[i + 1] = value;
      }
    }
    return copy;
  }

  private static String[] plusKey(String[] entry, String key) {
    String[] copy = Arrays.copyOf(entry, entry.length + 2);
    copy[entry.length] = "submissionKey";
    copy[entry.length + 1] = key;
    return copy;
  }

  // ---- S-02a ----

  @Test
  void 注文の入力に_届け日の範囲を日付の欄の上に出す() {
    long bouquetId = shop.bouquet("記念日のバラ", 5000);
    DeliveryWindow window = windowOf(bouquetId);

    Page page = customer().get("/orders/new?bouquetId=" + bouquetId);

    assertThat(page.body())
        .containsPattern("(?s)data-testid=\"window\".*" + "id=\"deliveryDate\"")
        .contains(text.customerDate(window.earliest()), text.customerDate(window.latest()));
  }

  @Test
  void 範囲が空の花束は_注文できないと伝え_確認へ進むボタンを出さない() {
    long bouquetId = shop.bouquet("記念日のバラ", 5000);
    jdbc.update("update catalog.item set lead_time_days = 365");

    Page page = customer().get("/orders/new?bouquetId=" + bouquetId);

    assertThat(page.status()).isEqualTo(200);
    assertThat(page.body())
        .contains("この花束は、今は注文できません。", "data-testid=\"choose-again\"")
        .doesNotContain("data-testid=\"to-confirm\"");
  }

  @Test
  @Tag("u8")
  void 範囲が空の花束へ直接送ると_届け日を選べないと伝え_確認へ進ませない() {
    long bouquetId = shop.bouquet("記念日のバラ", 5000);
    jdbc.update("update catalog.item set lead_time_days = 365");

    Page page =
        customer()
            .post(
                "/orders/confirm?bouquetId=" + bouquetId,
                withValue(TestShop.orderEntry(bouquetId), "deliveryDate", "2026-12-30"));

    assertThat(page.status()).isEqualTo(422);
    assertThat(page.body())
        .contains("この花束は、今は届け日を選べません。花材の入荷を待つか、別の花束を選んでください。")
        .doesNotContain("data-testid=\"to-confirm\"");
    assertThat(countOf("ordering.order_submission")).isZero();
  }

  @Test
  void 届け日が早すぎると_最短の日を示し_入力を残す() {
    long bouquetId = shop.bouquet("記念日のバラ", 5000);
    DeliveryWindow window = windowOf(bouquetId);

    Page page =
        customer()
            .post(
                "/orders/confirm?bouquetId=" + bouquetId,
                withValue(TestShop.orderEntry(bouquetId), "deliveryDate", "2026-12-21"));

    assertThat(page.status()).isEqualTo(422);
    assertThat(page.body())
        .contains(
            "1 か所を直してください。",
            "この花束を届けられる最短の日は " + text.customerDate(window.earliest()) + "です。",
            "aria-invalid=\"true\"");
    assertThat(page.field("recipientName")).isEqualTo("例 花子");
    assertThat(countOf("ordering.order_submission")).isZero();
  }

  @Test
  void 届け日が遅すぎると_最長の日を示す() {
    long bouquetId = shop.bouquet("記念日のバラ", 5000);
    DeliveryWindow window = windowOf(bouquetId);

    Page page =
        customer()
            .post(
                "/orders/confirm?bouquetId=" + bouquetId,
                withValue(
                    TestShop.orderEntry(bouquetId),
                    "deliveryDate",
                    window.latest().plusDays(1).toString()));

    assertThat(page.status()).isEqualTo(422);
    assertThat(page.body()).contains("届け日は " + text.customerDate(window.latest()) + "までで選んでください。");
  }

  @Test
  void メッセージが長すぎると_今の文字数を示す() {
    long bouquetId = shop.bouquet("記念日のバラ", 5000);

    Page page =
        customer()
            .post(
                "/orders/confirm?bouquetId=" + bouquetId,
                withValue(TestShop.orderEntry(bouquetId), "message", "あ".repeat(201)));

    assertThat(page.status()).isEqualTo(422);
    assertThat(page.body()).contains("200 文字以内で入力してください。今は 201 文字です。");
  }

  // ---- S-02b、S-02c ----

  @Test
  void 確定のときに範囲の外になっていたら_受注を作らず_入力を残して最短の日を示す() {
    long bouquetId = shop.bouquet("記念日のバラ", 5000);
    HttpBrowser taro = customer();
    Page confirmation =
        taro.post("/orders/confirm?bouquetId=" + bouquetId, TestShop.orderEntry(bouquetId));
    DeliveryWindow window = windowOf(bouquetId);

    Page page =
        taro.post(
            "/orders",
            plusKey(
                withValue(TestShop.orderEntry(bouquetId), "deliveryDate", "2026-12-21"),
                confirmation.field("submissionKey")));

    assertThat(page.status()).isEqualTo(422);
    assertThat(page.body())
        .contains("この花束を届けられる最短の日は " + text.customerDate(window.earliest()) + "です。");
    assertThat(page.field("recipientName")).isEqualTo("例 花子");
    assertThat(countOf("ordering.customer_order")).isZero();
  }

  @Test
  void 取り消された注文の完了の画面は_取り消されたと示し_受け付けたとは出さない() {
    long bouquetId = shop.bouquet("記念日のバラ", 5000);
    HttpBrowser taro = customer();
    Page confirmation =
        taro.post("/orders/confirm?bouquetId=" + bouquetId, TestShop.orderEntry(bouquetId));
    taro.post(
        "/orders", plusKey(TestShop.orderEntry(bouquetId), confirmation.field("submissionKey")));
    HttpBrowser staff = clerk();
    assertThat(staff.get(STAFF_ORDER).status()).isEqualTo(200);
    assertThat(staff.post(CANCEL).status()).isEqualTo(200);

    Page done = taro.get("/orders/00001");

    assertThat(done.status()).isEqualTo(200);
    assertThat(done.body())
        .contains("この注文は取り消されました。", "2026 年 12 月 21 日（月）", "00001")
        .doesNotContain("ご注文を受け付けました", "例 窓子", "取り消したスタッフ", "例 花子 さん");
    assertThat(done.headers().firstValue("Cache-Control"))
        .hasValueSatisfying(v -> assertThat(v).contains("no-store"));
  }

  // ---- S-03 ----

  @Test
  void 受注一覧は_条件とページをアドレスに残し_個人情報をアドレスに入れない() {
    shop.orders(60);
    HttpBrowser staff = clerk();

    Page first = staff.get("/staff/orders");
    Page second = staff.get("/staff/orders?page=2");

    assertThat(first.body())
        .contains("60 件中 1〜50 件", "aria-live=\"polite\"", "次のページ")
        .doesNotContain("前のページ");
    assertThat(first.body())
        .containsPattern("href=\"/staff/orders\\?page=2\"[^>]*aria-label=\"次のページ（2 / 2）\"");
    assertThat(second.body()).contains("60 件中 51〜60 件", "前のページ").doesNotContain("次のページ");
    assertThat(second.body()).doesNotContainPattern("href=\"[^\"]*(例 太郎|例 花子)");
    assertThat(second.headers().firstValue("Cache-Control"))
        .hasValueSatisfying(v -> assertThat(v).contains("no-store"));
  }

  @Test
  void 受注一覧は_条件に合う受注だけを出し_合うものがなければそう伝える() {
    shop.orders(5);
    jdbc.update("update ordering.customer_order set status = 'ACCEPTED' where order_number = 1");
    HttpBrowser staff = clerk();

    Page byShipping = staff.get("/staff/orders?shippingDate=2026-12-25");
    Page none = staff.get("/staff/orders?status=CANCELLED");

    assertThat(byShipping.body()).contains("1 件中 1〜1 件", "00001");
    assertThat(none.body()).contains("条件に合う受注はありません。").doesNotContain("data-testid=\"orders\"");
  }

  @Test
  void 受注一覧は_取り消した受注に取消の文字を付け_電話の受注に電話の印を付ける() {
    shop.orders(2);
    jdbc.update(
        "update ordering.customer_order set channel = 'PHONE', customer_id = null"
            + " where order_number = 2");
    HttpBrowser staff = clerk();
    staff.get(STAFF_ORDER);
    staff.post(CANCEL);

    Page page = staff.get("/staff/orders");

    assertThat(page.body()).containsPattern("(?s)00001.*取消").containsPattern("(?s)00002.*電話");
  }

  // ---- S-11 ----

  @Test
  void 詳細は_注文したときの内容を出し_メッセージがなければそう示す() {
    shop.orders(2);
    jdbc.update("update ordering.customer_order set message = null where order_number = 2");
    HttpBrowser staff = clerk();

    Page withMessage = staff.get(STAFF_ORDER);
    Page without = staff.get("/staff/orders/00002");

    assertThat(withMessage.body())
        .contains("00001", "記念日のバラ", "赤バラ", "例 花子", "おめでとう", "WEB", "data-testid=\"cancel\"");
    assertThat(without.body()).contains("メッセージはありません");
    assertThat(withMessage.headers().firstValue("Cache-Control"))
        .hasValueSatisfying(v -> assertThat(v).contains("no-store"));
  }

  @Test
  void 詳細は_作り変えた文字を文字として出し_消去済みの項目はそのまま示す() {
    shop.orders(1);
    jdbc.update(
        "update ordering.customer_order set recipient_name = ?, message = '消去済み'",
        "<script>alert(1)</script>");

    Page page = clerk().get(STAFF_ORDER);

    assertThat(page.body())
        .contains("&lt;script&gt;alert(1)&lt;/script&gt;", "消去済み")
        .doesNotContain("<script>alert(1)");
  }

  @Test
  void 出荷日になった受注には_取り消すボタンの代わりに理由を出す() {
    shop.orders(1);
    shipToday();

    Page page = clerk().get(STAFF_ORDER);

    assertThat(page.body()).contains("出荷日の前日までしか取り消せません").doesNotContain("data-testid=\"cancel\"");
  }

  @Test
  void 取り消しの確認の画面は_同じ内容のフォームを持つ() {
    shop.orders(1);

    Page page = clerk().get(CANCEL);

    assertThat(page.status()).isEqualTo(200);
    assertThat(page.body())
        .contains("00001", "method=\"post\"", "action=\"/staff/orders/1/cancel\"", "name=\"_csrf\"")
        .contains("受注を取り消す");
  }

  @Test
  void 取り消しは_印があれば受注を取り消し_同じ画面に結果を出す() {
    shop.orders(1);
    HttpBrowser staff = clerk();
    staff.get(STAFF_ORDER);

    Page page = staff.post(CANCEL);

    assertThat(page.status()).isEqualTo(200);
    assertThat(page.body()).contains("この受注を取り消しました。", "role=\"status\"", "取消");
    assertThat(jdbc.queryForObject("select status from ordering.customer_order", String.class))
        .isEqualTo("CANCELLED");
  }

  @Test
  void 取り消しは_印がなければ_403_で何も変えない() {
    shop.orders(1);
    HttpBrowser staff = clerk();
    staff.get(STAFF_ORDER);

    Page page = staff.postRaw(CANCEL, "");

    assertThat(page.status()).isEqualTo(403);
    assertThat(jdbc.queryForObject("select status from ordering.customer_order", String.class))
        .isEqualTo("ACCEPTED");
  }

  @Test
  void 取り消しは_GET_では動かない() {
    shop.orders(1);
    clerk().get(CANCEL);

    assertThat(jdbc.queryForObject("select status from ordering.customer_order", String.class))
        .isEqualTo("ACCEPTED");
  }

  @Test
  void ほかの人が先に取り消していたら_最新の状態と理由を出す() {
    shop.orders(1);
    HttpBrowser staff = clerk();
    staff.get(STAFF_ORDER);
    clerk().post(CANCEL);

    Page page = staff.post(CANCEL);

    assertThat(page.status()).isEqualTo(409);
    assertThat(page.body())
        .contains("ほかの人が先に取り消しました。", "取消")
        .doesNotContain("data-testid=\"cancel\"");
  }

  @Test
  void 開いている間に出荷日になっていたら_取り消さず理由を出す() {
    shop.orders(1);
    HttpBrowser staff = clerk();
    staff.get(STAFF_ORDER);
    shipToday();

    Page page = staff.post(CANCEL);

    assertThat(page.status()).isEqualTo(409);
    assertThat(page.body()).contains("出荷日の前日までしか取り消せません");
    assertThat(jdbc.queryForObject("select status from ordering.customer_order", String.class))
        .isEqualTo("ACCEPTED");
  }

  @Test
  void 注文番号が数でない_またはない受注は_見つからないとだけ示す() {
    HttpBrowser staff = clerk();

    assertThat(staff.get("/staff/orders/abc").status()).isEqualTo(404);
    assertThat(staff.get("/staff/orders/99999").status()).isEqualTo(404);
    assertThat(staff.get("/staff/orders/99999/cancel").status()).isEqualTo(404);
    assertThat(staff.post("/staff/orders/99999/cancel").status()).isEqualTo(404);
  }

  @Test
  void 受注スタッフでなければ_受注の画面は同じ決まった行き先になる() {
    shop.orders(1);
    HttpBrowser florist =
        new HttpBrowser(port).withSession(testAccounts.loggedInStaff(Role.FLORIST));
    HttpBrowser taro = customer();

    Page forFlorist = florist.get(STAFF_ORDER);

    assertThat(forFlorist.status()).isEqualTo(403);
    assertThat(forFlorist.body()).contains("この画面は使えません").doesNotContain("東京都例区例町");
    assertThat(taro.get(STAFF_ORDER).location()).startsWith("/staff/login");
  }
}
