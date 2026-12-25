package com.bouquet;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.shared.Role;
import com.microsoft.playwright.Page;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * U8 の電話注文の画面（S-12）と、S-03 のボタン、S-11 の注意書きを、本物のブラウザーで通して確かめます。axe の検査、キーボードだけの操作、375 px
 * の幅の横スクロール、スクリプトを止めた流れです（NFR2.26〜NFR2.28、NFR3.5、NFR8.68）。
 */
@Tag("u8")
class PhoneOrderScreensTest extends BrowserTest {

  private static final String PHONE = "/staff/orders/phone";

  private final ScreenInspection screens = new ScreenInspection();

  private Page clerk(int width, boolean javaScript) {
    return open(width, javaScript, testAccounts.loggedInStaff(Role.ORDER_CLERK));
  }

  private static void fillPhoneOrder(Hands hands, String bouquetLabel) {
    hands.enter("orderer.name", "例 電話子");
    hands.enter("orderer.phone", "000-0000-0101");
    hands.choose("bouquetId", bouquetLabel);
    hands.enterDate("deliveryDate", 2026, 12, 25);
    hands.enter("recipientName", "例 花子");
    hands.enter("recipientAddress", "東京都例区例町 1-2-3");
    hands.enter("recipientPhone", "000-0000-0002");
    hands.enter("message", "お誕生日おめでとう");
  }

  private int orders() {
    return jdbc.queryForObject("select count(*) from ordering.customer_order", Integer.class);
  }

  @Test
  void 一覧のボタンから開き_登録して詳細で読み合わせる_誤りと停止の画面も検査する() {
    shop.bouquet("Rose", 5000);
    Page staff = clerk(DESKTOP_WIDTH, true);
    staff.navigate("/staff/orders");
    screens.inspect("S-03（電話注文のボタン）", staff);
    staff.getByTestId("phone-order-open").click();
    assertPath(staff, PHONE);
    assertThat(staff.locator("#deliveryDate-hint"))
        .containsText("花束を選んでから登録すると、届けられる最短の日と最長の日が分かります");
    screens.inspect("S-12", staff);

    Hands hands = new Hands.Mouse(staff);
    fillPhoneOrder(hands, "Rose　5,000 円（税込み）");
    hands.enter("orderer.name", "");
    staff.getByTestId("register").click();
    assertThat(staff.getByTestId("orderer.name-error")).containsText("お名前を入力してください。");
    assertThat(staff.getByTestId("recipientName")).hasValue("例 花子");
    screens.inspectError("S-12", staff, staff.getByTestId("orderer.name"));
    assertThat(orders()).isZero();

    hands.enter("orderer.name", "例 電話子");
    hands.enterDate("deliveryDate", 2026, 12, 21);
    staff.getByTestId("register").click();
    assertThat(staff.getByTestId("deliveryDate-error")).containsText("この花束を届けられる最短の日は");
    assertThat(orders()).isZero();
    hands.enterDate("deliveryDate", 2026, 12, 25);
    staff.getByTestId("register").click();
    assertPath(staff, "/staff/orders/00001");
    assertThat(staff.getByTestId("channel")).containsText("電話");
    assertThat(staff.getByTestId("orderer")).containsText("例 電話子");
    assertThat(staff.getByTestId("already-placed")).hasCount(0);
    screens.inspect("S-11（電話注文）", staff);

    long stopped = shop.bouquet("Stop", 3000);
    staff.navigate(PHONE);
    fillPhoneOrder(hands, "Stop　3,000 円（税込み）");
    jdbc.update("update catalog.bouquet set sale_status = 'STOPPED' where bouquet_id = ?", stopped);
    staff.getByTestId("register").click();
    assertThat(staff.getByTestId("alert")).containsText("この花束は、販売を停止しました。");
    assertThat(staff.getByTestId("choose-again")).isVisible();
    assertThat(staff.getByTestId("recipientName")).hasValue("例 花子");
    screens.inspectError("S-12（販売停止）", staff, staff.getByTestId("alert"));
    screens.assertAll();
  }

  @Test
  void 販売中の花束がないときは_その旨を出し_登録の操作を出さない() {
    shop.bouquet("Rose", 5000);
    jdbc.update("update catalog.bouquet set sale_status = 'STOPPED'");
    Page staff = clerk(DESKTOP_WIDTH, true);
    staff.navigate(PHONE);

    assertThat(staff.getByTestId("no-bouquets")).isVisible();
    assertThat(staff.getByTestId("register")).hasCount(0);
    screens.inspect("S-12（花束なし）", staff);
    screens.assertAll();
  }

  @Test
  void キーボードだけで_開いて登録し_詳細へ移れる() {
    shop.bouquet("Rose", 5000);
    Page staff = clerk(DESKTOP_WIDTH, true);
    staff.navigate("/staff/orders");
    Hands keys = new Hands.Keyboard(staff);

    keys.use("phone-order-open");
    fillPhoneOrder(keys, "Rose　5,000 円（税込み）");
    keys.use("register");

    assertPath(staff, "/staff/orders/00001");
    assertThat(staff.getByTestId("channel")).containsText("電話");
  }

  @Test
  void 幅_375_px_でも横にはみ出さない() {
    shop.bouquet("Rose", 5000);
    Page staff = clerk(PHONE_WIDTH, true);
    staff.navigate(PHONE);
    screens.inspect("S-12（375 px）", staff);
    new Hands.Mouse(staff).enter("message", "あ".repeat(201));
    staff.getByTestId("register").click();
    screens.inspect("S-12（375 px、誤り）", staff);
    screens.assertAll();
  }

  @Test
  void スクリプトを止めても_登録できる() {
    long bouquetId = shop.bouquet("Rose", 5000);
    Page staff = clerk(DESKTOP_WIDTH, false);
    staff.navigate(PHONE);
    Hands hands = new Hands.Mouse(staff);
    fillPhoneOrder(hands, "Rose　5,000 円（税込み）");
    assertThat(staff.getByTestId("bouquetId")).hasValue(String.valueOf(bouquetId));

    staff.getByTestId("register").click();

    assertPath(staff, "/staff/orders/00001");
    assertThat(orders()).isEqualTo(1);
  }

  @Test
  void 同じ確定用の番号で送り直すと_受注は_1_件のまま_詳細に注意書きが一度だけ出る() {
    shop.bouquet("Rose", 5000);
    Page staff = clerk(DESKTOP_WIDTH, true);
    staff.navigate(PHONE);
    Hands hands = new Hands.Mouse(staff);
    fillPhoneOrder(hands, "Rose　5,000 円（税込み）");
    // 戻って送り直すのと同じ状況を、同じ内容を 1 度先に送ることで作る
    staff.evaluate(
        """
        () => {
          const form = document.querySelector('form[data-busy]');
          return fetch(form.action, {
            method: 'POST',
            body: new URLSearchParams(new FormData(form)),
            redirect: 'manual',
          });
        }
        """);
    assertThat(orders()).isEqualTo(1);
    hands.enter("recipientName", "例 別宛");

    staff.getByTestId("register").click();

    assertPath(staff, "/staff/orders/00001");
    assertThat(staff.getByTestId("already-placed"))
        .containsText("この注文は、先に登録済みです。送り直した内容は保存されていません。");
    assertThat(staff.getByTestId("orderer")).containsText("例 電話子");
    assertThat(orders()).isEqualTo(1);
    screens.inspect("S-11（先に登録済み）", staff);

    staff.reload();
    assertThat(staff.getByTestId("already-placed")).hasCount(0);
    assertThat(staff).hasURL(Pattern.compile(".*/staff/orders/00001"));
    screens.assertAll();
  }
}
