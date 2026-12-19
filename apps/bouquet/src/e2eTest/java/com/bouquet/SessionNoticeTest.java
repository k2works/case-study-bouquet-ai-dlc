package com.bouquet;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.screen.Credentials;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.TestClock;
import com.microsoft.playwright.Clock;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Date;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 期限の 5 分前の知らせ、延長、期限での移動を、サーバーとブラウザーの時計を進めて確かめます。
 *
 * <p>AC2.3.5、AC2.3.7、AC5.1.3、AC5.1.6、BR10.3〜BR10.5、NFR2.5、NFR2.6、NFR6.7、NFR9.3 を確かめます。
 */
@Tag("u2")
class SessionNoticeTest extends BrowserTest {

  private static final String ORDER_INPUT = "/orders/new?bouquetId=1";
  private static final String ORDER_LOGIN = "/login?return=%2Forders%2Fnew%3FbouquetId%3D1";
  private static final String WARNING = "あと 5 分でログインが切れます。切れると、保存していない内容は消えます。";
  private static final String EXPIRED = "時間がたったため、もう一度ログインしてください。";

  private OffsetDateTime serverNow;

  @BeforeEach
  void 花束を用意して時計をそろえる() {
    shop.bouquet("記念日のバラ", 5000);
    serverNow = TestClock.DEFAULT_NOW;
    testClock.set(serverNow);
  }

  @ParameterizedTest(name = "ブラウザーの時計のずれ：{0} 日")
  @ValueSource(ints = {0, 1, -1})
  void 五分前に知らせ_延ばすと_入れかけの内容とキーボードの位置が残る(int shiftedDays) {
    Page page = openAt(PHONE_WIDTH, testAccounts.loggedInCustomer(), ORDER_INPUT, shiftedDays);
    page.getByTestId("recipientName").fill("例 花子");
    pass(page, Duration.ofMinutes(114));
    assertThat(page.getByTestId("session-warning")).hasCount(0);

    pass(page, Duration.ofMinutes(1));

    assertThat(page.getByTestId("session-warning")).containsText(WARNING);
    // 知らせは読み上げるだけで、入力の位置は動かさない
    assertThat(page.getByTestId("session-notice")).hasAttribute("role", "status");
    assertThat(page.getByTestId("recipientName")).isFocused();
    page.getByTestId("extend").click();
    assertThat(page.getByTestId("session-notice")).hasText("ログインを延ばしました。");
    assertThat(page.getByTestId("recipientName")).isFocused();
    assertThat(page.getByTestId("recipientName")).hasValue("例 花子");

    pass(page, Duration.ofMinutes(114));
    assertThat(page.getByTestId("session-warning")).hasCount(0);
    fillOrder(page);
    page.getByTestId("to-confirm").click();
    assertThat(main(page)).containsText("まだ注文は終わっていません");
  }

  @Test
  void スタッフも_キーボードだけで延ばせて_元の欄へ戻る() {
    Page page =
        openAt(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.PURCHASER), "/staff/items/new", 0);
    page.getByTestId("shelfLifeDays").fill("5");
    pass(page, Duration.ofMinutes(116));
    assertThat(page.getByTestId("session-warning")).containsText(WARNING);

    // 途中の部品を通って、知らせのボタンまで戻る
    while (!page.getByTestId("extend")
        .evaluate("button => button === document.activeElement")
        .equals(true)) {
      page.keyboard().press("Shift+Tab");
    }
    page.keyboard().press("Enter");

    assertThat(page.getByTestId("session-notice")).hasText("ログインを延ばしました。");
    assertThat(page.getByTestId("shelfLifeDays")).isFocused();
    assertThat(page.getByTestId("shelfLifeDays")).hasValue("5");
  }

  @Test
  void ほかの画面で期限が延びていたら_知らせを出さず_出ていれば消す() {
    Page page = openAt(PHONE_WIDTH, testAccounts.loggedInCustomer(), ORDER_INPUT, 0);
    Page other = page.context().newPage();
    pass(page, Duration.ofMinutes(60));
    other.navigate("/");
    // 知らせの時刻の確かめの答えを受け取ってから、続きの時間を進める。通信の途中で時計だけを進めると、答えを待つ上限にかかる
    page.waitForResponse("**/session", () -> pass(page, Duration.ofSeconds(55 * 60 + 5)));
    pass(page, Duration.ofMinutes(4));
    assertThat(page.getByTestId("session-warning")).hasCount(0);

    pass(page, Duration.ofMinutes(57));
    assertThat(page.getByTestId("session-warning")).isVisible();
    other.navigate("/");
    showAgain(page);
    assertThat(page.getByTestId("session-warning")).hasCount(0);
  }

  @Test
  void ほかの画面でログインし直した後でも_延ばせて_そのまま送れる() {
    Credentials taro = testAccounts.customer("例 太郎", "taro@example.com");
    Page page = openAt(PHONE_WIDTH, SessionToken.NONE, ORDER_LOGIN, 0);
    login(page, taro);
    assertPath(page, ORDER_INPUT);
    fillOrder(page);
    Page other = page.context().newPage();
    other.navigate("/login");
    login(other, taro);
    assertThat(other.getByTestId("customer-name")).isVisible();

    pass(page, Duration.ofMinutes(116));
    page.getByTestId("extend").click();
    assertThat(page.getByTestId("session-notice")).hasText("ログインを延ばしました。");
    page.getByTestId("to-confirm").click();

    assertThat(main(page)).containsText("まだ注文は終わっていません");
  }

  @Test
  void 得意先は_期限になるとログインへ移り_ログインすると元の画面へ戻る() {
    Credentials taro = testAccounts.customer("例 太郎", "taro@example.com");
    Page page = openAt(PHONE_WIDTH, SessionToken.NONE, ORDER_LOGIN, 0);
    login(page, taro);
    assertPath(page, ORDER_INPUT);

    pass(page, Duration.ofMinutes(119));
    assertPath(page, ORDER_INPUT);
    pass(page, Duration.ofMinutes(1));

    assertPath(page, ORDER_LOGIN + "&notice=expired");
    assertThat(page.getByTestId("notice")).hasText(EXPIRED);
    login(page, taro);
    assertPath(page, ORDER_INPUT);
  }

  @Test
  void スタッフは_眠っていた機器が期限の後に動き出すと_すぐにログインへ移る() {
    Page page =
        openAt(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.values()), "/staff/items/new", 0);

    // 途中の刻みがなく、一度に 3 時間進む
    testClock.set(serverNow.plusHours(3));
    page.clock().fastForward("03:00:00");

    assertPath(page, "/staff/login?return=%2Fstaff%2Fitems%2Fnew&notice=expired");
    assertThat(page.getByTestId("notice")).hasText(EXPIRED);
  }

  @Test
  void ほかの画面でログアウトしていたら_期限切れとは言わずにログインへ移る() {
    Page page = openAt(PHONE_WIDTH, testAccounts.loggedInCustomer(), ORDER_INPUT, 0);
    jdbc.update("delete from accounts.login_session");

    showAgain(page);

    assertPath(page, ORDER_LOGIN);
    assertThat(page.getByTestId("notice")).hasCount(0);
  }

  @Test
  void 延ばせなければ_知らせを残し_もう一度試せる() {
    Page page = openAt(PHONE_WIDTH, testAccounts.loggedInCustomer(), ORDER_INPUT, 0);
    page.getByTestId("recipientName").fill("例 花子");
    pass(page, Duration.ofMinutes(116));
    page.route("**/session/extend", Route::abort);

    page.getByTestId("extend").click();

    assertThat(page.getByTestId("session-warning")).containsText("延ばせませんでした。もう一度お試しください。");
    assertThat(page.getByTestId("recipientName")).hasValue("例 花子");
    page.unroute("**/session/extend");
    page.getByTestId("extend").click();
    assertThat(page.getByTestId("session-notice")).hasText("ログインを延ばしました。");
  }

  @Test
  void 期限を読めなくても_五分前には知らせ_期限にはログインへ移る() {
    Page page = openAt(PHONE_WIDTH, testAccounts.loggedInCustomer(), ORDER_INPUT, 0);
    page.route("**/session", Route::abort);

    pass(page, Duration.ofMinutes(116));
    assertThat(page.getByTestId("session-warning")).isVisible();
    pass(page, Duration.ofMinutes(4));

    assertPath(page, ORDER_LOGIN);
  }

  @Test
  void 離れた画面の中身は隠れ_戻ったときは確かめてから出す() {
    Page page = openAt(PHONE_WIDTH, testAccounts.loggedInCustomer(), ORDER_INPUT, 0);

    page.evaluate("dispatchEvent(new PageTransitionEvent('pagehide', { persisted: true }))");
    assertThat(main(page)).isHidden();
    page.evaluate("dispatchEvent(new PageTransitionEvent('pageshow', { persisted: true }))");
    assertThat(main(page)).isVisible();

    page.evaluate("dispatchEvent(new PageTransitionEvent('pagehide', { persisted: true }))");
    jdbc.update("delete from accounts.login_session");
    page.evaluate("dispatchEvent(new PageTransitionEvent('pageshow', { persisted: true }))");
    assertPath(page, ORDER_LOGIN);
  }

  /** ブラウザーの時計を止められるようにしてから、画面を開きます。 */
  private Page openAt(int width, SessionToken token, String path, int shiftedDays) {
    Page page = token.isPresent() ? open(width, token) : open(width);
    page.clock()
        .install(
            new Clock.InstallOptions()
                .setTime(Date.from(serverNow.plusDays(shiftedDays).toInstant())));
    page.navigate(path);
    return page;
  }

  /** サーバーとブラウザーの時計を、同じだけ進めます。 */
  private void pass(Page page, Duration time) {
    serverNow = serverNow.plus(time);
    testClock.set(serverNow);
    page.clock().runFor(time.toMillis());
  }

  /** ほかの画面から、この画面へ戻ってきたことにします。 */
  private static void showAgain(Page page) {
    page.evaluate("document.dispatchEvent(new Event('visibilitychange'))");
  }

  private static void login(Page page, Credentials credentials) {
    page.getByTestId("email").fill(credentials.email());
    page.getByTestId("password").fill(credentials.password());
    page.getByTestId("login").click();
  }
}
