package com.example.bouquet.gateway;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.screen.Browsers;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.assertions.LocatorAssertions;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * S7
 * 電話の注文の流れの画面（BR38.3、BR38.5、BR39.1、BR39.2、BR39.6、BR39.8、BR41.4、RD58、RD59、RD62、NFR3.26、NFR3.27、NFR9.24、NFR10.13）。
 * 保存を遅らせる部品と、受注を読めなくする部品は試験のアプリにしかないので、試験のアプリの上で動かす。
 */
@Tag("u8")
@DisplayName("S7 電話の注文の流れの画面")
class PhoneOrderScreenIT extends EntryTestApp {

  private static final Pattern NUMBER = Pattern.compile("電話の注文 (A-\\d{4,}) ");
  private static final String UNKNOWN = "結果を確かめられませんでした。もう一度「この内容で受け付ける」を押してください。受注が重なることはありません";
  private static final String DIFFERS = "先に送った内容で、受け付けています。直した内容は入っていません";
  private static final String UNREADABLE = "受注を読み込めないため、内容を示せません。入力し直さないでください";

  private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Tokyo"));
  private String bouquetId;
  private String recipientName;
  private String loginName;
  private String password;

  @BeforeEach
  void prepare() {
    String mark = UUID.randomUUID().toString().substring(0, 8);
    bouquetId = registerBouquet("流れを見る電話の花束 " + mark, "3");
    recipientName = "見本 流れ " + mark;
    loginName = "phone-screen-" + mark;
    password = registerStaff(loginName);
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("キーボードだけで、S2 のボタンから花束を選び、入力し、確かめ、受け付けられる。誤りの一覧と S2 の知らせに操作の場所が移る（BR38.3、NFR9.24）")
  void worksWithKeyboardOnly(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      logIn(page);
      page.getByTestId("phone-order-new").focus();
      page.keyboard().press("Enter");
      assertThat(page.locator("h1")).hasText("電話の注文を入力する");

      page.getByTestId("phone-order-confirm").focus();
      page.keyboard().press("Enter");
      assertThat(page.getByTestId("error-list")).isVisible();
      assertThat(Browsers.focused(page)).isEqualTo("error-list");

      page.getByTestId("phone-order-bouquet").focus();
      page.getByTestId("phone-order-bouquet").selectOption(bouquetId);
      fillByKeyboard(page);
      page.keyboard().press("Enter");
      assertThat(page.locator("h1")).hasText("電話の注文の内容を確かめる");

      page.getByTestId("phone-order-place").focus();
      page.keyboard().press("Enter");
      assertThat(page.getByTestId("phone-order-notice")).isVisible();
      assertThat(Browsers.focused(page)).isEqualTo("phone-order-notice");
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("花束を選ばずに「内容を確認する」を押すと、送らずに「花束を選んでください」を一覧の最初と欄の下に示す（BR38.5）")
  void asksForBouquetWithoutSending(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      logIn(page);
      page.navigate(url("/staff/phone-orders/new"));
      List<String> sent = new ArrayList<>();
      page.onRequest(request -> sent.add(request.url()));

      page.getByTestId("phone-order-confirm").click();

      assertThat(page.getByTestId("error-list").locator("li").first()).hasText("花束を選んでください");
      assertThat(page.locator("#bouquetId-error")).hasText("誤り：花束を選んでください");
      assertThat(sent).noneMatch(address -> address.contains("/staff/phone-orders/check"));
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("入力があるときにメニュー、「受注一覧に戻る」、ログアウトを押すと確認の窓が出る。確認の画面ではいつも出る。送る 4 つのボタンでは出ない（RD60、RD62）")
  void confirmsLeavingUnsavedInput(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      logIn(page);
      page.navigate(url("/staff/phone-orders/new"));
      // 入力がないときは、確かめずに移る
      page.getByTestId("menu-projection").click();
      assertThat(page).hasURL(url("/staff/projection"));

      page.navigate(url("/staff/phone-orders/new"));
      page.getByTestId("recipient-name").fill(recipientName);
      for (String leave : List.of("menu-projection", "back-to-orders", "logout")) {
        page.getByTestId(leave).click();
        assertThat(page.locator("#unsaved-dialog")).isVisible();
        page.getByTestId("dialog-back").click();
        assertThat(page.locator("h1")).hasText("電話の注文を入力する");
      }
      // 画面での確かめで送るのを止めたときは、移っていないので、そのあとも確かめる
      page.getByTestId("phone-order-confirm").click();
      assertThat(page.getByTestId("error-list")).isVisible();
      page.getByTestId("menu-projection").click();
      assertThat(page.locator("#unsaved-dialog")).isVisible();
      page.getByTestId("dialog-back").click();

      fillEntry(page);
      page.getByTestId("phone-order-confirm").click();
      assertThat(page.locator("h1")).hasText("電話の注文の内容を確かめる");
      page.getByTestId("menu-projection").click();
      assertThat(page.locator("#unsaved-dialog")).isVisible();
      page.getByTestId("dialog-back").click();

      page.getByTestId("phone-order-edit").click();
      assertThat(page.locator("h1")).hasText("電話の注文を入力する");
      page.getByTestId("phone-order-confirm").click();
      page.getByTestId("phone-order-place").click();
      assertThat(page.getByTestId("phone-order-notice")).isVisible();
      assertThat(page.locator("#unsaved-dialog")).isHidden();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("保存が 11 秒かかると、結果が分からないと示し、押し直すと同じ受注番号の知らせで、受注は 1 件（BR39.2、BR41.4）")
  void showsUnknownAndKeepsOneOrder(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      logIn(page);
      confirmOrder(page);

      whileOrderSavingWaits(
          Duration.ofSeconds(11),
          () -> {
            page.getByTestId("phone-order-place").click();
            assertThat(page.getByTestId("phone-order-place")).isDisabled();
            assertThat(page.getByTestId("phone-order-edit")).isDisabled();
            assertThat(page.getByTestId("phone-order-place")).hasText("送信しています…");
            assertThat(page.getByTestId("phone-order-unknown"))
                .isVisible(new LocatorAssertions.IsVisibleOptions().setTimeout(12_000));
            assertThat(page.getByTestId("phone-order-unknown")).hasText(UNKNOWN);
            page.waitForTimeout(2_000);
            return null;
          });
      page.getByTestId("phone-order-place").click();

      String number = shownNumber(page);
      assertThat(page.getByTestId("phone-order-notice")).containsText("を受け付けました");
      assertThat(ordersFor(recipientName)).isEqualTo(1);
      assertThat(number).isNotBlank();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("受け付けたあと「戻る」で押し直すと同じ受注番号、直して送ると「先に送った内容」の知らせで、受注は 1 件のまま（BR39.2、BR39.4）")
  void keepsFirstOrderOnResend(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      logIn(page);
      confirmOrder(page);
      page.getByTestId("phone-order-place").click();
      String number = shownNumber(page);

      page.goBack();
      assertThat(page.locator("h1")).hasText("電話の注文の内容を確かめる");
      page.getByTestId("phone-order-place").click();
      assertThat(shownNumber(page)).isEqualTo(number);

      page.goBack();
      int before = log().length();
      page.getByTestId("phone-order-edit").click();
      page.getByTestId("recipient-name").fill(recipientName + " 直し");
      page.getByTestId("delivery-date").selectOption(today.plusDays(5).toString());
      page.getByTestId("phone-order-confirm").click();
      page.getByTestId("phone-order-place").click();

      assertThat(page.getByTestId("phone-order-notice")).containsText(DIFFERS);
      assertThat(shownNumber(page)).isEqualTo(number);
      assertThat(ordersFor(recipientName)).isEqualTo(1);
      assertThat(ordersFor(recipientName + " 直し")).isZero();
      assertThat(log().substring(before)).contains("resent=true differs=true channel=phone");
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("受け付けのあとに一覧か内容を読めないときも、受注番号と「入力し直さないでください」を示し、受注は 1 件（BR39.4、RD59）")
  void explainsUnreadableAfterPlacing(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      logIn(page);
      confirmOrder(page);
      whileOrderListBreaks(() -> {
        page.getByTestId("phone-order-place").click();
        assertThat(page.getByTestId("phone-order-notice")).containsText(UNREADABLE);
        return null;
      });
      assertThat(Browsers.focused(page)).isEqualTo("phone-order-notice");

      recipientName = recipientName + " 内容";
      page.navigate(url("/staff/orders"));
      confirmOrder(page);
      whileOrderReadingBreaks(() -> {
        page.getByTestId("phone-order-place").click();
        assertThat(page.getByTestId("phone-order-notice")).containsText(UNREADABLE);
        return null;
      });
      assertThat(ordersFor(recipientName)).isEqualTo(1);
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("JavaScript を止めても、誤り、確認、受け付け、読み直しを通せて、読み直すと知らせがもう一度出て、受注は増えない（NFR10.13）")
  void worksWithoutScripts(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPageWithoutScripts(1280);
      logIn(page);
      page.navigate(url("/staff/phone-orders/new"));
      page.getByTestId("phone-order-confirm").click();
      assertThat(page.getByTestId("error-list").locator("li").first()).hasText("花束を選んでください");

      fillEntry(page);
      page.getByTestId("phone-order-confirm").click();
      assertThat(page.locator("h1")).hasText("電話の注文の内容を確かめる");
      page.getByTestId("phone-order-place").click();
      String number = shownNumber(page);

      page.reload();
      assertThat(page.getByTestId("phone-order-notice"))
          .containsText("電話の注文 " + number + " を受け付けました");
      assertThat(ordersFor(recipientName)).isEqualTo(1);
    }
  }

  private void logIn(Page page) {
    page.navigate(url("/staff/login"));
    page.getByTestId("login-name").fill(loginName);
    page.getByTestId("login-password").fill(password);
    page.getByTestId("login-submit").click();
    page.waitForURL(url("/staff/orders"));
  }

  /** S2 のボタンから S7 を開き、入力して確認の画面まで進む。 */
  private void confirmOrder(Page page) {
    page.getByTestId("phone-order-new").click();
    fillEntry(page);
    page.getByTestId("phone-order-confirm").click();
    assertThat(page.locator("h1")).hasText("電話の注文の内容を確かめる");
  }

  private void fillEntry(Page page) {
    page.getByTestId("phone-order-bouquet").selectOption(bouquetId);
    page.getByTestId("delivery-date").selectOption(today.plusDays(3).toString());
    page.getByTestId("recipient-name").fill(recipientName);
    page.getByTestId("recipient-address").fill("架空県見本市 2-3-4");
    page.getByTestId("recipient-phone").fill("000-0000-0008");
    page.getByTestId("customer-name").fill("見本 受付");
    page.getByTestId("customer-phone").fill("000-0000-0009");
  }

  /** 届け日から先を、Tab と文字の入力だけで埋め、「内容を確認する」に操作の場所を置く。 */
  private void fillByKeyboard(Page page) {
    page.keyboard().press("Tab");
    page.getByTestId("delivery-date").selectOption(today.plusDays(3).toString());
    for (String value :
        List.of(recipientName, "架空県見本市 2-3-4", "000-0000-0008", "", "見本 受付", "000-0000-0009", "")) {
      page.keyboard().press("Tab");
      if (!value.isEmpty()) {
        page.keyboard().insertText(value);
      }
    }
    page.keyboard().press("Tab");
    Locator focused = page.locator(":focus");
    assertThat(focused).hasAttribute("data-testid", "phone-order-confirm");
  }

  private static String shownNumber(Page page) {
    Locator notice = page.getByTestId("phone-order-notice");
    assertThat(notice).isVisible();
    Matcher number = NUMBER.matcher(notice.textContent());
    assertThat(number.find()).as(notice.textContent()).isTrue();
    return number.group(1);
  }

  private int ordersFor(String name) {
    return database
        .sql("SELECT COUNT(*) FROM orders WHERE recipient_name = :name")
        .param("name", name)
        .query(Integer.class)
        .single();
  }

  private String url(String path) {
    return "http://localhost:" + port + path;
  }
}
