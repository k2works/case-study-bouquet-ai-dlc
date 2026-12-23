package com.bouquet;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.bouquet.shared.Role;
import com.bouquet.testing.HttpBrowser;
import com.microsoft.playwright.Page;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * U4 の画面を、本物のブラウザーで通して確かめます。注文の入力から完了、受注の一覧、詳細、取り消しの小窓、キーボードだけの操作、 axe
 * の検査と横スクロールです（NFR2.12〜NFR2.16、NFR3.5）。
 */
@Tag("u4")
class OrderingScreensTest extends BrowserTest {

  private final ScreenInspection screens = new ScreenInspection();

  private Page clerk(boolean javaScript) {
    return open(DESKTOP_WIDTH, javaScript, testAccounts.loggedInStaff(Role.ORDER_CLERK));
  }

  private Page clerk() {
    return clerk(true);
  }

  @Test
  void 注文の入力から完了まで_誤りと取り消された後の画面も検査する() {
    long bouquetId = shop.bouquet("記念日のバラ", 5000);
    Page customer = open(PHONE_WIDTH, testAccounts.loggedInCustomer());
    customer.navigate("/orders/new?bouquetId=" + bouquetId);
    assertThat(customer.getByTestId("window")).containsText("届け日は、");
    screens.inspect("S-02a", customer);

    fillOrder(customer);
    customer.getByTestId("deliveryDate").fill("2026-12-21");
    customer.getByTestId("message").fill("あ".repeat(201));
    customer.getByTestId("to-confirm").click();
    assertThat(customer.getByTestId("deliveryDate-error")).containsText("この花束を届けられる最短の日は");
    assertThat(customer.getByTestId("message-error")).containsText("今は 201 文字です。");
    screens.inspectError("S-02a（届け日とメッセージ）", customer, customer.getByTestId("deliveryDate"));

    customer.getByTestId("deliveryDate").fill("2026-12-25");
    customer.getByTestId("message").fill("お誕生日おめでとう");
    customer.getByTestId("to-confirm").click();
    assertThat(customer.getByTestId("place-order")).isVisible();
    screens.inspect("S-02b", customer);
    customer.getByTestId("place-order").click();
    assertPath(customer, "/orders/00001");
    assertThat(customer.getByRole(com.microsoft.playwright.options.AriaRole.HEADING))
        .containsText("ご注文を受け付けました");
    screens.inspect("S-02c", customer);

    Page staff = clerk();
    staff.navigate("/staff/orders/00001");
    staff.getByTestId("cancel").click();
    staff.getByTestId("confirm-cancel").click();
    assertThat(staff.getByTestId("cancelled-now")).isVisible();

    customer.reload();
    assertThat(customer.getByTestId("cancelled")).containsText("この注文は取り消されました。");
    assertThat(customer.getByText("ご注文を受け付けました")).hasCount(0);
    screens.inspect("S-02c（取消）", customer);
    screens.assertAll();
  }

  @Test
  void 届け日を選べない花束の画面() {
    long bouquetId = shop.bouquet("記念日のバラ", 5000);
    jdbc.update("update catalog.item set lead_time_days = 365");
    Page customer = open(PHONE_WIDTH, testAccounts.loggedInCustomer());
    customer.navigate("/orders/new?bouquetId=" + bouquetId);

    assertThat(customer.getByText("この花束は、今は注文できません。")).isVisible();
    assertThat(customer.getByTestId("to-confirm")).hasCount(0);
    screens.inspect("S-02a（範囲が空）", customer);
    screens.assertAll();
  }

  @Test
  void 受注の一覧は_絞り込みとページと誤りと空の状態を示す() {
    shop.orders(60);
    Page staff = clerk();
    staff.navigate("/staff/orders");
    assertThat(staff.getByTestId("count")).hasText("60 件中 1〜50 件");
    assertThat(staff.getByTestId("order")).hasCount(50);
    screens.inspect("S-03", staff);

    staff.getByTestId("next").click();
    assertPath(staff, "/staff/orders?page=2");
    assertThat(staff.getByTestId("count")).hasText("60 件中 51〜60 件");
    screens.inspect("S-03（2 ページ目）", staff);

    staff.navigate("/staff/orders?status=CANCELLED");
    assertThat(staff.getByTestId("empty")).containsText("条件に合う受注はありません");
    screens.inspect("S-03（0 件）", staff);

    staff.navigate("/staff/orders?deliveryDate=zzz");
    screens.inspectError("S-03（条件の誤り）", staff, staff.getByTestId("deliveryDate"));

    staff.navigate("/staff/orders");
    staff.getByTestId("shippingDate").fill("2026-12-25");
    staff.getByTestId("filter-submit").click();
    assertThat(staff).hasURL(java.util.regex.Pattern.compile(".*shippingDate=2026-12-25.*"));
    assertThat(staff.getByTestId("order")).hasCount(2);
    screens.assertAll();
  }

  @Test
  void 取り消しの小窓は_見出しに位置を置き_戻ると開いたボタンへ位置を戻す() {
    shop.orders(1);
    Page staff = clerk();
    staff.navigate("/staff/orders/00001");
    screens.inspect("S-11", staff);

    staff.getByTestId("cancel").click();
    assertThat(staff.getByTestId("cancel-dialog")).isVisible();
    assertThat(staff.locator("#cancel-title")).isFocused();
    screens.inspect("S-11（取り消しの小窓）", staff);

    staff.keyboard().press("Escape");
    assertThat(staff.getByTestId("cancel-dialog")).isHidden();
    assertThat(staff.getByTestId("cancel")).isFocused();

    staff.getByTestId("cancel").click();
    staff.getByTestId("keep").click();
    assertThat(staff.getByTestId("cancel-dialog")).isHidden();
    assertThat(staff.getByTestId("cancel")).isFocused();

    staff.getByTestId("cancel").click();
    staff.getByTestId("confirm-cancel").click();
    assertThat(staff.getByTestId("cancelled-now")).isVisible();
    assertThat(staff.getByTestId("status")).hasText("取消");
    assertThat(staff.getByTestId("cancel")).hasCount(0);
    screens.inspect("S-11（取り消した後）", staff);
    screens.assertAll();
  }

  @Test
  void スクリプトを止めても_確認の画面から取り消せる() {
    shop.orders(1);
    Page staff = clerk(false);
    staff.navigate("/staff/orders/00001");
    staff.getByTestId("cancel").click();
    assertPath(staff, "/staff/orders/1/cancel");
    // スクリプトがないと axe を差し込めないので、この画面の検査は、動くときの小窓と同じ内容の部品で行う
    assertThat(staff.getByTestId("order-summary")).isVisible();

    staff.getByTestId("confirm-cancel").click();
    assertThat(staff.getByTestId("cancelled-now")).isVisible();
  }

  @Test
  void キーボードだけで_一覧から詳細を開き取り消せる() {
    shop.orders(3);
    Page staff = clerk();
    staff.navigate("/staff/orders");
    Hands keys = new Hands.Keyboard(staff);

    keys.use("open-order");
    keys.use("cancel");
    assertThat(staff.getByTestId("cancel-dialog")).isVisible();
    keys.use("confirm-cancel");

    assertThat(staff.getByTestId("cancelled-now")).isVisible();
  }

  @Test
  void 取り消せない詳細と_先に取り消された知らせの画面() {
    shop.orders(2);
    Page staff = clerk();
    staff.navigate("/staff/orders/00001");
    HttpBrowser other =
        new HttpBrowser(port).withSession(testAccounts.loggedInStaff(Role.ORDER_CLERK));
    other.get("/staff/orders/00001");
    other.post("/staff/orders/1/cancel");
    staff.getByTestId("cancel").click();
    staff.getByTestId("confirm-cancel").click();
    assertThat(staff.getByTestId("alert")).containsText("ほかの人が先に取り消しました。");
    screens.inspectError("S-11（先に取り消し）", staff, staff.getByTestId("alert"));

    jdbc.update(
        "update ordering.customer_order set shipping_date = date '2026-12-21',"
            + " delivery_date = date '2026-12-22' where order_number = 2");
    staff.navigate("/staff/orders/00002");
    assertThat(staff.getByTestId("cancel-refusal")).containsText("出荷日の前日までしか取り消せません");
    screens.inspect("S-11（取り消せない日）", staff);
    screens.assertAll();
  }

  @Test
  void 長い文字でも横にはみ出さない() {
    shop.orders(1);
    jdbc.update(
        "update ordering.customer_order set orderer_name = ?, recipient_name = ?,"
            + " recipient_address = ?, message = ?",
        "W".repeat(100),
        "花".repeat(100),
        "i".repeat(200),
        "あ".repeat(200));
    Page staff = clerk();
    staff.navigate("/staff/orders");
    screens.inspect("S-03（長い文字）", staff);
    staff.navigate("/staff/orders/00001");
    screens.inspect("S-11（長い文字）", staff);
    screens.assertAll();
  }
}
