package com.example.bouquet.gateway;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.TestPasswords;
import com.example.bouquet.TestPhotos;
import com.example.bouquet.bootstrap.StaffCommandRunner;
import com.example.bouquet.screen.Browsers;
import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.staffaccess.application.ExpiryCheck;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.FilePayload;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("u7")
@DisplayName("時刻を進める画面の試験（知らせの窓と 30 分の時間切れ）")
class SessionTimeoutScreenIT extends ClockedScreenTestApp {

  /** 終わる 2 分前の少しあと。答えを受けた時刻と、受け取る側の秒の切り捨ての分だけ余らせる。 */
  private static final Duration UNTIL_WARNING = Duration.ofMinutes(28).plusSeconds(3);

  private static final Path SCREENS = Path.of("target", "u7-screens");

  private static final Duration BEFORE_WARNING = Duration.ofMinutes(27).plusSeconds(50);
  private static final String WARNING_TEXT = "操作がないため、あと 2 分でログアウトします。続けて使うときは「続けて使う」を押してください";

  @Test
  @DisplayName("進められる時計の土台で起動し、ログインして S2 を開ける。画面には残りの 30 分が渡る")
  void opensOrdersOnAdjustableClock() {
    try (Browsers browsers = Browsers.open("chrome")) {
      Page page = loggedIn(browsers, "clock-start");

      assertThat(page).hasTitle("受注一覧｜フレール・メモワール スタッフ用");
      assertThat(page.locator("meta[name='bouquet-session-remaining']"))
          .hasAttribute("content", "1800000");
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("終わる 2 分前に知らせの窓が開き、Tab は窓の中だけを回る。Esc は「続けて使う」と同じに延ばし、元の場所に戻る（BR34.4、RD52、NFR9.21）")
  void warnsTwoMinutesBefore(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = loggedIn(browsers, "warn");
      page.getByTestId("menu-projection").focus();

      advance(page, BEFORE_WARNING);
      assertThat(warning(page)).isHidden();
      advance(page, UNTIL_WARNING.minus(BEFORE_WARNING));

      assertWarningShown(page);
      assertThat(tabStops(page, "Tab", 4))
          .containsExactly(
              "session-logout", "session-continue", "session-logout", "session-continue");
      assertThat(tabStops(page, "Shift+Tab", 2))
          .containsExactly("session-logout", "session-continue");
      Browsers.assertAccessible(page);
      Browsers.assertNoSidewaysScroll(page);

      page.keyboard().press("Escape");

      assertThat(warning(page)).isHidden();
      page.waitForFunction("() => document.activeElement?.dataset.testid === 'menu-projection'");
      assertExtended(page);
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("消す確かめの窓を開いたままでも、知らせの窓が前に出る。「続けて使う」で延び、確かめの窓の元の場所に戻る（BR34.4、RD52）")
  void warnsOverOtherDialog(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = loggedIn(browsers, "over");
      registerMaterial("知らせの花材（" + channel + "）");
      page.navigate(url("/staff/materials"));
      page.getByTestId("material-edit").first().click();
      page.getByTestId("material-remove").click();
      Locator removal = page.getByTestId("remove-dialog");
      assertThat(removal).isVisible();
      page.waitForFunction("() => document.activeElement?.dataset.testid === 'remove-back'");

      advance(page, UNTIL_WARNING);

      assertWarningShown(page);
      assertThat(tabStops(page, "Tab", 2)).containsExactly("session-logout", "session-continue");
      page.getByTestId("session-continue").click();

      assertThat(warning(page)).isHidden();
      assertThat(removal).isVisible();
      page.waitForFunction("() => document.activeElement?.dataset.testid === 'remove-back'");
      assertExtended(page);
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("知らせの窓の「ログアウトする」で、離れる前の確認を出さずに S1 に移り、ログイン中の状態が終わる（BR34.4、BR34.9）")
  void logsOutFromWarning(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = loggedIn(browsers, "leave");
      String session = sessionId(page);
      List<String> confirmations = new ArrayList<>();
      page.onDialog(dialog -> {
        confirmations.add(dialog.type());
        dialog.dismiss();
      });

      advance(page, UNTIL_WARNING);
      assertWarningShown(page);
      page.getByTestId("session-logout").click();

      page.waitForURL(url("/staff/login"));
      assertThat(confirmations).isEmpty();
      assertThat(staffAccess.checkExpiry(session, now())).isEqualTo(new ExpiryCheck.NotLoggedIn());
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("S2 から S6 のどれでも、知らせの窓を開いたときに axe の違反がなく、幅 1,280 で横に動かさずに見える（NFR9.21、NFR10.10）")
  void warningIsUsableOnEveryScreen(String channel) {
    String materialId = registerMaterial("どの画面の花材（" + channel + "）");
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = loggedIn(browsers, "every");
      for (String address :
          List.of(
              "/staff/orders",
              "/staff/projection",
              "/staff/stock?materialId=" + materialId,
              "/staff/materials",
              "/staff/bouquets")) {
        page.navigate(url(address));

        advance(page, UNTIL_WARNING);

        assertWarningShown(page);
        Browsers.assertAccessible(page);
        Browsers.assertNoSidewaysScroll(page);
        page.keyboard().press("Escape");
        assertThat(warning(page)).isHidden();
      }
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"part", "screen", "photo", "continue"})
  @DisplayName(
      "一部の入れ替え、画面の入れ替え、写真の受け取り、「続けて使う」のどれでも延び、そこから 15 分では窓が出ず、S2 を開いても S1 に移らない（BR34.5、NFR3.24）")
  void extendsOnEveryAnswer(String operation) {
    String materialId = registerMaterial("延びる花材（" + operation + "）");
    try (Browsers browsers = Browsers.open("chrome")) {
      Page page = loggedIn(browsers, "extend-" + operation);
      Duration untilOperation =
          operation.equals("continue") ? UNTIL_WARNING : Duration.ofMinutes(20);
      page.navigate(url(addressFor(operation, materialId)));

      advance(page, untilOperation);
      operate(page, operation);
      advance(page, Duration.ofMinutes(15));

      assertThat(warning(page)).isHidden();
      page.navigate(url("/staff/orders"));
      assertThat(page).hasURL(url("/staff/orders"));
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName(
      "終わる時刻に着くと、延ばさない確かめで ended を受け、離れる前の確認を出さずに S1 の 30 分の文に移る。受注の内容は残らない（BR34.8、NFR8.13、SD43）")
  void movesToLoginAtEnd(String channel) {
    String recipient = "見本 時間切れ" + channel.length();
    placeOrder("時間切れの花束（" + channel + "）", recipient);
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = loggedIn(browsers, "end");
      List<String> confirmations = watchConfirmations(page);
      assertThat(page.content()).contains(recipient);

      advance(page, Duration.ofMinutes(30).plusSeconds(3));

      page.waitForURL(url("/staff/login?reason=expired"));
      assertThat(page.getByTestId("login-expired")).isVisible();
      assertThat(page.content()).doesNotContain(recipient);
      assertThat(confirmations).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"unsaved", "removal"})
  @DisplayName("S4 に保存していない入力を残しても、消す確かめの窓を開いていても、終わる時刻に確かめずに残らず S1 に移る（BR34.4、NFR8.13）")
  void leavesUnsavedInputAtEnd(String state) {
    String materialId = registerMaterial("残さない花材（" + state + "）");
    try (Browsers browsers = Browsers.open("chrome")) {
      Page page = loggedIn(browsers, "leave-" + state);
      List<String> confirmations = watchConfirmations(page);
      if (state.equals("unsaved")) {
        page.navigate(url("/staff/stock?materialId=" + materialId));
        page.getByTestId("lot-quantity").fill("12");
      } else {
        page.navigate(url("/staff/materials"));
        page.getByTestId("material-edit").first().click();
        page.getByTestId("material-remove").click();
        assertThat(page.getByTestId("remove-dialog")).isVisible();
      }

      advance(page, Duration.ofMinutes(30).plusSeconds(3));

      page.waitForURL(url("/staff/login?reason=expired"));
      assertThat(page.getByTestId("login-expired")).isVisible();
      assertThat(confirmations).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"abort", "wait", "fault"})
  @DisplayName("延ばさない確かめの答えがないときは、5 秒待ってから本文と窓を消し、決まった文と S1 へのリンクだけを示す。「終わった」は書かない（NFR8.13、SD43）")
  void closesScreenWithoutAnswer(String failure) {
    String recipient = "見本 答えなし" + failure.length();
    placeOrder("答えのない花束（" + failure + "）", recipient);
    try (Browsers browsers = Browsers.open("chrome")) {
      Page page = loggedIn(browsers, "closed-" + failure);
      List<Route> held = new ArrayList<>();
      page.route(
          address -> address.contains("/staff/session/expiry"),
          route -> {
            held.add(route);
            switch (failure) {
              case "abort" -> route.abort();
              case "fault" -> route.fulfill(new Route.FulfillOptions().setStatus(500));
              default -> {
                // 答えを返さずに持ったままにする
              }
            }
          });

      // 確かめを送った時刻を 0.5 秒の幅で決めるため、終わる時刻の少し前から小刻みに進める
      advance(page, Duration.ofMinutes(29).plusSeconds(57));
      while (held.isEmpty()) {
        advance(page, Duration.ofMillis(500));
      }
      advance(page, Duration.ofMillis(4_000));
      assertThat(page.getByTestId("session-closed")).hasCount(0);
      advance(page, Duration.ofMillis(1_000));

      Locator closed = page.getByTestId("session-closed");
      assertThat(closed).hasText("アプリにつながらないため、画面を閉じました。アプリが動いていることを確かめてから、ログインし直してください");
      assertThat(page.getByTestId("session-closed-login")).hasAttribute("href", "/staff/login");
      assertThat(page.locator("dialog")).hasCount(0);
      assertThat(page.content()).doesNotContain(recipient);
      assertThat(page.evaluate("localStorage.getItem('bouquet.session.ended')")).isNull();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("画面を閉じたあとに、ほかのタブが終わる時刻を延ばしても、閉じた画面は時計を動かさず、窓を開かず、誤りも起きない（SD43、レビューの所見）")
  void closedScreenIgnoresLaterExtension(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page closed = loggedIn(browsers, "closed-then-extended");
      List<String> errors = new ArrayList<>();
      closed.onPageError(errors::add);
      closed.route(address -> address.contains("/staff/session/expiry"), Route::abort);
      advance(closed, Duration.ofMinutes(30).plusSeconds(6));
      assertThat(closed.getByTestId("session-closed")).isVisible();

      // ほかのタブが、保存場所の終わる時刻を新しく 30 分先にする
      Page other = closed.context().newPage();
      other.navigate(url("/staff/login"));
      other.evaluate(
          "localStorage.setItem('bouquet.session.endsAt', String(Date.now() + 30 * 60 * 1000))");
      closed.bringToFront();
      advance(closed, UNTIL_WARNING);

      assertThat(errors).isEmpty();
      assertThat(closed.locator("dialog")).hasCount(0);
      assertThat(closed.getByTestId("session-closed")).isVisible();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("片方のタブでログアウトすると、もう片方のタブも 2 秒以内に S1 に移る（BR34.9、SD39、SD42、AC5.1.6）")
  void logoutReachesOtherTab(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page first = loggedIn(browsers, "tabs-out");
      Page second = first.context().newPage();
      second.navigate(url("/staff/projection"));

      first.bringToFront();
      first.getByTestId("logout").click();

      first.waitForURL(url("/staff/login"));
      second.waitForURL(url("/staff/login"), new Page.WaitForURLOptions().setTimeout(2_000));
      assertThat(second.getByTestId("login-expired")).hasCount(0);
    }
  }

  @Test
  @DisplayName("ログアウトの答えが決まった形でないときは、フォームをそのまま送り直し、S1 に移る（SD39）")
  void resendsLogoutFormOnUnknownAnswer() {
    try (Browsers browsers = Browsers.open("chrome")) {
      Page page = loggedIn(browsers, "resend");
      String session = sessionId(page);
      List<String> methods = new ArrayList<>();
      page.route(
          address -> address.endsWith("/staff/logout"),
          route -> {
            methods.add(route.request().headerValue("x-xsrf-token") == null ? "form" : "fetch");
            if (methods.size() == 1) {
              route.fulfill(new Route.FulfillOptions().setStatus(500).setBody("x"));
            } else {
              route.resume();
            }
          });

      page.getByTestId("logout").click();

      page.waitForURL(url("/staff/login"));
      assertThat(methods).containsExactly("fetch", "form");
      assertThat(staffAccess.checkExpiry(session, now())).isEqualTo(new ExpiryCheck.NotLoggedIn());
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("片方のタブで操作すると、もう片方の終わる時刻もいちばん遅い値に延び、知らせの窓が出ない（BR34.5）")
  void otherTabFollowsLatestEnd(String channel) {
    registerMaterial("タブどうしの花材（" + channel + "）");
    try (Browsers browsers = Browsers.open(channel)) {
      Page first = loggedIn(browsers, "tabs-ext");
      Page second = first.context().newPage();
      second.navigate(url("/staff/orders"));
      first.bringToFront();
      first.navigate(url("/staff/projection"));

      advance(first, Duration.ofMinutes(20));
      first.getByTestId("projection-days-30").click();
      first.waitForFunction("() => !document.querySelector('[data-part][aria-busy]')");
      // もう片方のタブが自分の終わる時刻だけで数えていれば、ここで窓が出る
      advance(first, Duration.ofMinutes(8).plusSeconds(3));
      assertThat(warning(second)).isHidden();
      advance(first, Duration.ofMinutes(7));

      assertThat(warning(first)).isHidden();
      assertThat(warning(second)).isHidden();
      assertThat(second).hasURL(url("/staff/orders"));
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"cookieless", "staleLogin", "forged"})
  @DisplayName("印を送らない S1、古い S1 での誤り、保存場所への直接の書き込みでは、ログイン中のタブは移らず、入力も残る（SD42、NFR5.8）")
  void otherTabIgnoresFalseEnds(String cause) {
    String materialId = registerMaterial("移らない花材（" + cause + "）");
    try (Browsers browsers = Browsers.open("chrome")) {
      Page stale = newPage(browsers);
      stale.navigate(url("/staff/login"));
      Page working = stale.context().newPage();
      String loginName = "false-end-" + cause.toLowerCase(java.util.Locale.ROOT);
      logIn(working, loginName, registerStaff(loginName));
      working.navigate(url("/staff/stock?materialId=" + materialId));
      working.getByTestId("lot-quantity").fill("34");

      switch (cause) {
        case "cookieless" -> {
          // ほかのサイト（about:blank）から開いた S1 には、SameSite=Strict の印が届かない
          Page outside = stale.context().newPage();
          outside.setContent("<a href=\"" + url("/staff/login") + "\" id=\"go\">S1</a>");
          outside.click("#go");
          outside.waitForURL(url("/staff/login"));
        }
        case "staleLogin" -> {
          stale.getByTestId("login-name").fill(loginName);
          stale.getByTestId("login-password").fill("wrong-" + loginName);
          stale.getByTestId("login-submit").click();
          stale.waitForLoadState();
        }
        default ->
            stale.evaluate(
                "localStorage.setItem('bouquet.session.ended', JSON.stringify({ reason: 'expired', at: Date.now(), nonce: 'forged' }))");
      }
      working.waitForTimeout(2_000);

      assertThat(working).hasURL(url("/staff/stock?materialId=" + materialId));
      assertThat(working.getByTestId("lot-quantity")).hasValue("34");
      assertThat(staffAccess.checkExpiry(sessionId(working), now()))
          .isInstanceOf(ExpiryCheck.Active.class);
    }
  }

  @Test
  @DisplayName("ログイン、操作、時間切れ、ログアウトのあとも、保存場所には終わる時刻と「終わった」しかなく、印、名前、目印の値がない（SD42、NFR8.14）")
  void storesNoSecretsInBrowser() {
    registerMaterial("保存場所の花材");
    try (Browsers browsers = Browsers.open("chrome")) {
      String loginName = "storage-" + UUID.randomUUID().toString().substring(0, 8);
      Page page = newPage(browsers);
      String password = registerStaff(loginName);
      logIn(page, loginName, password);
      List<String> sessions = new ArrayList<>(List.of(sessionId(page)));
      List<String> stored = new ArrayList<>(storedValues(page));
      page.navigate(url("/staff/projection"));
      page.getByTestId("projection-days-30").click();
      stored.addAll(storedValues(page));
      advance(page, Duration.ofMinutes(30).plusSeconds(3));
      page.waitForURL(url("/staff/login?reason=expired"));
      stored.addAll(storedValues(page));
      logIn(page, loginName, password);
      sessions.add(sessionId(page));
      page.getByTestId("logout").click();
      page.waitForURL(url("/staff/login"));
      stored.addAll(storedValues(page));

      assertThat(storedKeys(page)).isSubsetOf("bouquet.session.endsAt", "bouquet.session.ended");
      assertThat(String.join("\n", stored))
          .contains("bouquet.session.endsAt")
          .doesNotContain(loginName, "架空", "bouquet-staff", "bouquet-csrf");
      for (String session : sessions) {
        assertThat(String.join("\n", stored)).doesNotContain(session);
      }
    }
  }

  @Test
  @DisplayName("JavaScript が動かないときも、止める文と 30 分の文は出る。知らせの窓は出ない（BR34.6、RD54、NFR10.11）")
  void worksWithoutScripts() {
    String stopped = "noscript-stop-" + UUID.randomUUID().toString().substring(0, 8);
    registerStaff(stopped);
    try (Browsers browsers = Browsers.open("chrome")) {
      Page refused = browsers.newPageWithoutScripts(WIDTH);
      for (int attempt = 0; attempt < 6; attempt++) {
        submitLogin(refused, stopped, "wrong-" + attempt + "-" + stopped);
      }
      assertThat(refused.getByTestId("login-suspended")).hasText("続けて誤ったため、しばらくログインできません");

      String loginName = "noscript-" + UUID.randomUUID().toString().substring(0, 8);
      String password = registerStaff(loginName);
      Page page = browsers.newPageWithoutScripts(WIDTH);
      submitLogin(page, loginName, password);
      page.waitForURL(url("/staff/orders"));
      CLOCK.advance(Duration.ofMinutes(28).plusSeconds(3));
      assertThat(warning(page)).isHidden();
      CLOCK.advance(Duration.ofMinutes(2));
      page.getByTestId("menu-projection").click();

      page.waitForURL(url("/staff/login?reason=expired"));
      assertThat(page.getByTestId("login-expired"))
          .hasText("30 分操作がなかったため、ログアウトしました。もう一度ログインしてください");
    }
  }

  @Test
  @DisplayName("保存場所が使えないときは、タブごとに数える。使っていないタブの時計が、使っているタブの状態を終わらせない（RD54、BR34.8）")
  void idleTabKeepsWorkingTabWithoutStorage() {
    registerMaterial("保存場所なしの花材");
    try (Browsers browsers = Browsers.open("chrome")) {
      Page working = newPage(browsers);
      working
          .context()
          .addInitScript(
              "Object.defineProperty(window, 'localStorage', { get() { throw new DOMException('止めています', 'SecurityError'); } });");
      String loginName = "nostorage-" + UUID.randomUUID().toString().substring(0, 8);
      logIn(working, loginName, registerStaff(loginName));
      Page idle = working.context().newPage();
      idle.navigate(url("/staff/orders"));
      working.bringToFront();
      working.navigate(url("/staff/projection"));
      List<String> errors = new ArrayList<>();
      working.onPageError(errors::add);
      idle.onPageError(errors::add);

      advance(working, Duration.ofMinutes(20));
      working.getByTestId("projection-days-30").click();
      working.waitForFunction("() => !document.querySelector('[data-part][aria-busy]')");
      advance(working, Duration.ofMinutes(11));

      assertThat(idle).hasURL(url("/staff/orders"));
      assertThat(working).hasURL(url("/staff/projection?days=30"));
      assertThat(staffAccess.checkExpiry(sessionId(working), now()))
          .isInstanceOf(ExpiryCheck.Active.class);
      assertThat(errors).isEmpty();
    }
  }

  @Test
  @DisplayName(
      "通しの流れ：コマンドで登録した人が 5 回誤って止まり、15 分後にログインし、窓で続け、30 分で S1 に移る。再設定と停止もコマンドで行う（AC5.1.1 から AC5.1.5、AC5.2.1 から AC5.2.4）")
  void staffAccessFromStartToEnd() {
    String loginName = "flow-" + UUID.randomUUID().toString().substring(0, 8);
    String password = TestPasswords.random(16);
    String renewed = TestPasswords.random(16);
    StaffCommandRunner commands = new StaffCommandRunner(staffAccess, new JapanClock(CLOCK));
    assertThat(commands.register(loginName, "架空 通し", password))
        .containsExactly("スタッフを登録しました。ログイン名: " + loginName);
    placeOrder("通しの花束", "架空 通しの届け先");
    try (Browsers browsers = Browsers.open("chrome")) {
      Page page = newPage(browsers);
      for (int attempt = 0; attempt < 5; attempt++) {
        submitLogin(page, loginName, "wrong-" + attempt + "-" + loginName);
      }
      submitLogin(page, loginName, password);
      assertThat(page.getByTestId("login-suspended")).isVisible();

      advance(page, Duration.ofMinutes(15));
      logIn(page, loginName, password);
      page.getByText("架空 通しの届け先").first().click();
      page.waitForLoadState();
      advance(page, UNTIL_WARNING);
      assertThat(warning(page)).isVisible();
      page.getByTestId("session-continue").click();
      assertThat(warning(page)).isHidden();
      advance(page, Duration.ofMinutes(30).plusSeconds(3));
      page.waitForURL(url("/staff/login?reason=expired"));
      assertThat(page.getByTestId("login-expired"))
          .hasText("30 分操作がなかったため、ログアウトしました。もう一度ログインしてください");

      assertThat(commands.resetPassword(loginName, renewed)).hasSize(1);
      submitLogin(page, loginName, password);
      assertThat(page.getByTestId("login-problem")).hasText("ログイン名かパスワードが違います");
      logIn(page, loginName, renewed);
      assertThat(page).hasURL(url("/staff/orders"));

      assertThat(commands.disable(loginName)).hasSize(1);
      page.navigate(url("/staff/projection"));
      assertThat(page).hasURL(url("/staff/login"));
      submitLogin(page, loginName, renewed);
      assertThat(page.getByTestId("login-problem")).hasText("ログイン名かパスワードが違います");
    }
  }

  @Test
  @DisplayName(
      "人が見て確かめるため（NFR9.21）、S1 の 3 つの文、知らせの窓を開いた S2 から S6、答えがないときの画面の写真を、幅 1,280 で target/u7-screens に残す")
  void keepsScreensForReview() {
    String materialId = registerMaterial("写真の花材");
    placeOrder("写真の花束", "架空 写真の届け先");
    try (Browsers browsers = Browsers.open("chrome")) {
      String held = "photo-held-" + UUID.randomUUID().toString().substring(0, 8);
      registerStaff(held);
      Page login = newPage(browsers);
      submitLogin(login, held, "wrong-" + held);
      keep(login, "s1-rejected");
      for (int attempt = 0; attempt < 5; attempt++) {
        submitLogin(login, held, "wrong-" + attempt + "-" + held);
      }
      keep(login, "s1-suspended");
      login.navigate(url("/staff/login?reason=expired"));
      keep(login, "s1-expired");

      Page page = loggedIn(browsers, "photo");
      Map<String, String> screens = new LinkedHashMap<>();
      screens.put("s2", "/staff/orders");
      screens.put("s3", "/staff/projection");
      screens.put("s4", "/staff/stock?materialId=" + materialId);
      screens.put("s5", "/staff/materials");
      screens.put("s6", "/staff/bouquets");
      for (Map.Entry<String, String> screen : screens.entrySet()) {
        page.navigate(url(screen.getValue()));
        advance(page, UNTIL_WARNING);
        assertWarningShown(page);
        keep(page, screen.getKey() + "-warning");
        page.keyboard().press("Escape");
        assertThat(warning(page)).isHidden();
      }

      page.route(address -> address.contains("/staff/session/expiry"), Route::abort);
      advance(page, Duration.ofMinutes(30).plusSeconds(6));
      assertThat(page.getByTestId("session-closed")).isVisible();
      keep(page, "closed");
    }
    assertThat(SCREENS.resolve("closed.png")).exists();
    assertThat(SCREENS.resolve("s6-warning.png")).exists();
  }

  private static void keep(Page page, String name) {
    page.screenshot(
        new Page.ScreenshotOptions().setPath(SCREENS.resolve(name + ".png")).setFullPage(true));
  }

  private void submitLogin(Page page, String loginName, String password) {
    page.navigate(url("/staff/login"));
    page.getByTestId("login-name").fill(loginName);
    page.getByTestId("login-password").fill(password);
    page.getByTestId("login-submit").click();
    page.waitForLoadState();
  }

  @SuppressWarnings("unchecked")
  private static List<String> storedKeys(Page page) {
    return (List<String>) page.evaluate("Object.keys(localStorage)");
  }

  @SuppressWarnings("unchecked")
  private static List<String> storedValues(Page page) {
    return (List<String>)
        page.evaluate(
            "Object.keys(localStorage).map((key) => key + '=' + localStorage.getItem(key))");
  }

  private static String addressFor(String operation, String materialId) {
    return switch (operation) {
      case "part" -> "/staff/projection";
      case "screen" -> "/staff/stock?materialId=" + materialId;
      case "photo" -> "/staff/bouquets?add";
      default -> "/staff/orders";
    };
  }

  private void operate(Page page, String operation) {
    switch (operation) {
      case "part" -> {
        page.getByTestId("projection-days-30").click();
        page.waitForFunction("() => !document.querySelector('[data-part][aria-busy]')");
      }
      case "screen" -> {
        page.getByTestId("lot-arrived-on").fill(now().toLocalDate().toString());
        page.getByTestId("lot-quantity").fill("10");
        page.getByTestId("stock-save").click();
        assertThat(page.getByTestId("notice-success")).hasText("現在の在庫を保存しました");
      }
      case "photo" -> {
        page.getByTestId("photo-input")
            .setInputFiles(new FilePayload("flower.jpg", "image/jpeg", TestPhotos.jpeg(64, 48)));
        assertThat(page.getByTestId("photo-status")).hasText("写真を預かりました。保存すると、花束に付きます");
      }
      default -> {
        assertWarningShown(page);
        page.getByTestId("session-continue").click();
        assertThat(warning(page)).isHidden();
      }
    }
  }

  private static List<String> watchConfirmations(Page page) {
    List<String> confirmations = new ArrayList<>();
    page.onDialog(dialog -> {
      confirmations.add(dialog.type());
      dialog.dismiss();
    });
    return confirmations;
  }

  private static Locator warning(Page page) {
    return page.getByTestId("session-warning");
  }

  private static void assertWarningShown(Page page) {
    Locator warning = warning(page);
    assertThat(warning).isVisible();
    assertThat(warning).hasAttribute("role", "alertdialog");
    assertThat(warning).hasAttribute("aria-labelledby", "session-warning-heading");
    assertThat(warning).hasAttribute("aria-describedby", "session-warning-text");
    assertThat(warning.evaluate("dialog => dialog.matches(':modal')")).isEqualTo(true);
    assertThat(page.locator("#session-warning-heading")).hasText("まもなくログアウトします");
    assertThat(page.locator("#session-warning-text")).hasText(WARNING_TEXT);
    assertThat(page.getByTestId("session-continue")).hasText("続けて使う");
    assertThat(page.getByTestId("session-logout")).hasText("ログアウトする");
    page.waitForFunction("() => document.activeElement?.dataset.testid === 'session-continue'");
  }

  /** 受け取る側の最後に操作した日時が、今に進んでいる。 */
  private void assertExtended(Page page) {
    ExpiryCheck check = staffAccess.checkExpiry(sessionId(page), now());
    assertThat(check).isInstanceOf(ExpiryCheck.Active.class);
    assertThat(((ExpiryCheck.Active) check).remaining())
        .isGreaterThan(Duration.ofMinutes(29).plusSeconds(50));
  }

  private static List<String> tabStops(Page page, String key, int presses) {
    List<String> visited = new ArrayList<>();
    for (int press = 0; press < presses; press++) {
      page.keyboard().press(key);
      visited.add(Browsers.focused(page));
    }
    return visited;
  }
}
