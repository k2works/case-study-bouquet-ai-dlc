package com.example.bouquet.gateway;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.screen.Browsers;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * S2 の受注の取り消しの流れの画面（BR45.3、BR45.5、BR45.6、BR45.7、RD66、RD70、RD72、RD75、NFR3.30、NFR9.25、NFR9.26、
 * NFR10.14、NFR10.15、AC7.1.1、AC7.1.2）。取り消しや読み込みを壊す部品は試験のアプリにしかないので、試験のアプリの上で動かす。
 */
@Tag("u9")
@DisplayName("S2 の受注の取り消しの流れの画面")
class OrderCancelScreenIT extends EntryTestApp {

  private static final ZoneId TOKYO = ZoneId.of("Asia/Tokyo");
  private static final String CANCEL = "/staff/orders/cancel";

  private final OffsetDateTime now = OffsetDateTime.now(TOKYO).truncatedTo(ChronoUnit.SECONDS);
  private final LocalDate shipping = now.toLocalDate().plusDays(4);
  private String bouquetId;
  private String loginName;
  private String password;

  @BeforeEach
  void prepare() {
    String mark = UUID.randomUUID().toString().substring(0, 8);
    bouquetId = registerBouquet("画面で取り消す花束 " + mark, "2");
    loginName = "cancel-screen-" + mark;
    password = registerStaff(loginName);
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName(
      "キーボードだけで取り消せる。窓を開くと「取り消さずに戻る」に操作の場所があり、Tab は窓の中だけを回り、Esc と「取り消さずに戻る」では何も変わらずボタンに戻り、窓の外を押しても閉じない（BR45.3、NFR9.26）")
  void cancelsWithKeyboardOnly(String channel) {
    String number = placeOrder(bouquetId, shipping, now);
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      logIn(page);
      page.navigate(orderAddress(number));

      openDialogByKeyboard(page);
      assertThat(Browsers.focused(page)).isEqualTo("cancel-back");
      page.keyboard().press("Tab");
      assertThat(Browsers.focused(page)).isEqualTo("cancel-confirm");
      page.keyboard().press("Tab");
      assertThat(Browsers.focused(page)).isEqualTo("cancel-back");
      page.keyboard().press("Shift+Tab");
      assertThat(Browsers.focused(page)).isEqualTo("cancel-confirm");

      page.keyboard().press("Escape");
      assertThat(page.getByTestId("cancel-dialog")).isHidden();
      // 閉じた知らせのあとに戻すので、移るまで待つ
      assertThat(page.getByTestId("order-cancel")).isFocused();
      assertThat(statusOf(number)).isEqualTo("accepted");

      openDialogByKeyboard(page);
      page.mouse().click(5, 5);
      assertThat(page.getByTestId("cancel-dialog")).isVisible();
      page.getByTestId("cancel-back").focus();
      page.keyboard().press("Enter");
      assertThat(page.getByTestId("cancel-dialog")).isHidden();
      assertThat(page.getByTestId("order-cancel")).isFocused();
      assertThat(statusOf(number)).isEqualTo("accepted");

      openDialogByKeyboard(page);
      page.keyboard().press("Tab");
      page.keyboard().press("Enter");

      assertThat(page.getByTestId("cancel-notice"))
          .hasText("受注 " + number + " を取り消しました。在庫推移の出庫予定からも除きました");
      assertThat(Browsers.focused(page)).isEqualTo("cancel-notice");
      assertThat(page.getByTestId("order-cancel-state")).hasText("この受注は取り消しました");
      assertThat(page.getByTestId("order-cancel")).hasCount(0);
      assertThat(statusOf(number)).isEqualTo("cancelled");
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("「はい、取り消す」を続けて 2 回押しても、送っている間は押せず「取り消しています…」になり、取り消しの POST は 1 回だけ届く（NFR3.30）")
  void sendsCancelOnce(String channel) {
    String number = placeOrder(bouquetId, shipping, now);
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      logIn(page);
      page.navigate(orderAddress(number));
      page.getByTestId("order-cancel").click();
      assertThat(page.getByTestId("cancel-dialog")).isVisible();
      AtomicInteger sent = new AtomicInteger();
      page.onRequest(request -> {
        if (request.method().equals("POST") && request.url().endsWith(CANCEL)) {
          sent.incrementAndGet();
        }
      });
      // 送るときのボタンの様子を、移ったあとも読めるように残す。全画面用の動きの手順のあとに動く
      page.evaluate(
          "() => document.addEventListener('submit', (event) => sessionStorage.setItem('sent',"
              + " [event.submitter.textContent, event.submitter.disabled,"
              + " document.querySelector('[data-testid=cancel-back]').disabled].join('|')))");

      page.getByTestId("cancel-confirm").dblclick();

      assertThat(page.getByTestId("cancel-notice"))
          .hasText("受注 " + number + " を取り消しました。在庫推移の出庫予定からも除きました");
      assertThat(page.evaluate("sessionStorage.getItem('sent')")).isEqualTo("取り消しています…|true|true");
      assertThat(sent).hasValue(1);
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("同じ文脈の 2 つのページで同じ受注の窓を開き、片方で取り消してからもう片方で押すと「すでに取り消されています」で、取り消した日時は先のまま（RD70）")
  void secondPageSeesAlreadyCancelled(String channel) {
    String number = placeOrder(bouquetId, shipping, now);
    try (Browsers browsers = Browsers.open(channel)) {
      BrowserContext context = browsers.newContext(1280);
      Page first = context.newPage();
      logIn(first);
      Page second = context.newPage();
      for (Page page : List.of(first, second)) {
        page.navigate(orderAddress(number));
        page.getByTestId("order-cancel").click();
        assertThat(page.getByTestId("cancel-dialog")).isVisible();
      }

      first.getByTestId("cancel-confirm").click();
      assertThat(first.getByTestId("cancel-notice")).containsText("を取り消しました");
      String cancelledAt = first.getByTestId("order-cancelled-at").textContent();
      second.getByTestId("cancel-confirm").click();

      assertThat(second.getByTestId("cancel-notice")).hasText("受注 " + number + " は、すでに取り消されています");
      // 移った先の already でも、取り消しの知らせに操作の場所が移る（RD75）
      assertThat(Browsers.focused(second)).isEqualTo("cancel-notice");
      assertThat(second.getByTestId("order-cancelled-at")).hasText(cancelledAt);
      assertThat(statusOf(number)).isEqualTo("cancelled");
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("知らせが出たあと、アドレスに cancel がなく order は残り、読み直すと知らせのない、その受注を選んだ S2 になる（BR45.5）")
  void dropsCancelFromAddress(String channel) {
    String number = placeOrder(bouquetId, shipping, now);
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      logIn(page);
      page.navigate(orderAddress(number));
      page.getByTestId("order-cancel").click();
      page.getByTestId("cancel-confirm").click();
      assertThat(page.getByTestId("cancel-notice")).isVisible();

      assertThat(page).hasURL(orderAddress(number));
      page.reload();
      assertThat(page.getByTestId("cancel-notice")).hasCount(0);
      assertThat(page.getByTestId("order-detail-heading")).hasText("受注 " + number + " の内容");
      assertThat(Browsers.focused(page)).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName(
      "確かめの POST の答え、取り消しの故障、移った先の notFound で、開いたときの操作の場所が RD75 で決めた要素にある。ふつうの S2 の GET では移らない（NFR9.26。done、already、tooLate と取り消したあとに読めないときは、ほかの 3 つの試験で確かめる）")
  void movesFocusAsDecided(String channel) {
    String number = placeOrder(bouquetId, shipping, now);
    String onTheDay = placeOrder(bouquetId, now.toLocalDate(), now.minusDays(3));
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      logIn(page);

      page.navigate(orderAddress(number));
      assertThat(Browsers.focused(page)).isEmpty();

      // 取り消しの故障（500）
      page.getByTestId("order-cancel").click();
      whileOrderCancelBreaks(() -> {
        page.getByTestId("cancel-confirm").click();
        assertThat(page.getByTestId("cancel-notice")).containsText("受注を取り消せませんでした");
        return null;
      });
      assertThat(Browsers.focused(page)).isEqualTo("cancel-notice");

      // 確かめの POST の、一覧を読めない、内容を読めない
      page.navigate(orderAddress(number));
      checkWhile(page, "orders-failed", true);
      page.navigate(orderAddress(number));
      checkWhile(page, "order-detail-failed", false);

      // 出荷日の当日の受注は、GET では理由の文に移らず、確かめの POST では移る
      page.navigate(url("/staff/orders?shippingDate=" + now.toLocalDate() + "&order=" + onTheDay));
      assertThat(page.getByTestId("order-cancel-state")).isVisible();
      assertThat(Browsers.focused(page)).isEmpty();
      sendCheck(page, number, onTheDay);
      assertThat(page.getByTestId("cancel-dialog")).hasCount(0);
      assertThat(Browsers.focused(page)).isEqualTo("order-cancel-state");

      // 確かめの POST の、見つからない受注番号と、読めない受注番号
      sendCheck(page, number, "A-9999");
      assertThat(Browsers.focused(page)).isEqualTo("order-not-found");
      sendCheck(page, number, "A-12");
      assertThat(page.getByTestId("cancel-notice")).hasText("この受注は見つかりません。一覧から受注を選び直してください");
      assertThat(Browsers.focused(page)).isEqualTo("cancel-notice");

      // 移った先の S2 の、notFound
      page.navigate(url("/staff/orders?order=A-9999&cancel=notFound"));
      assertThat(Browsers.focused(page)).isEqualTo("order-not-found");
      assertThat(page).hasURL(url("/staff/orders?order=A-9999"));
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("取り消しの POST で移った先の tooLate と、取り消したあと一覧や内容を読めないときも、取り消しの知らせに操作の場所が移る（RD75、NFR9.26）")
  void movesFocusAfterCancel(String channel) {
    String onTheDay = placeOrder(bouquetId, now.toLocalDate(), now.minusDays(3));
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      logIn(page);

      // 窓を開いたあとに出荷日の当日の受注へ書き換えて送ると、移った先は tooLate
      openDialog(page, placeOrder(bouquetId, shipping, now));
      changeSent(page, onTheDay);
      page.getByTestId("cancel-confirm").click();
      assertThat(page.getByTestId("cancel-notice"))
          .hasText("出荷日の前日を過ぎたため、受注 " + onTheDay + " を取り消せませんでした");
      assertThat(Browsers.focused(page)).isEqualTo("cancel-notice");

      // 取り消したあと、移った先で一覧を読めない
      String listBroken = placeOrder(bouquetId, shipping, now);
      openDialog(page, listBroken);
      whileOrderListBreaks(() -> {
        page.getByTestId("cancel-confirm").click();
        assertThat(page.getByTestId("cancel-notice")).containsText("の取り消しは済んでいます");
        return null;
      });
      assertThat(Browsers.focused(page)).isEqualTo("cancel-notice");
      assertThat(statusOf(listBroken)).isEqualTo("cancelled");

      // 取り消したあと、移った先で内容を読めない
      String detailBroken = placeOrder(bouquetId, shipping, now);
      openDialog(page, detailBroken);
      whileOrderReadingBreaks(() -> {
        page.getByTestId("cancel-confirm").click();
        assertThat(page.getByTestId("cancel-notice")).containsText("の取り消しは済んでいます");
        return null;
      });
      assertThat(Browsers.focused(page)).isEqualTo("cancel-notice");
      assertThat(statusOf(detailBroken)).isEqualTo("cancelled");
    }
  }

  @Test
  @DisplayName("スクリプトを止めても、窓は開いたまま示され、取り消しと読み直しが行え、読み直すと同じ知らせで、受注は 1 回だけ変わる（BR45.3、NFR10.15）")
  void worksWithoutScripts() {
    String number = placeOrder(bouquetId, shipping, now);
    try (Browsers browsers = Browsers.open("chrome")) {
      Page page = browsers.newPageWithoutScripts(1280);
      logIn(page);
      page.navigate(orderAddress(number));
      page.getByTestId("order-cancel").click();
      assertThat(page.getByTestId("cancel-dialog")).isVisible();
      // 「取り消さずに戻る」は窓を閉じるだけで、何も送らない。ブラウザーの「戻る」で S2 に戻れる（Q19）
      page.getByTestId("cancel-back").click();
      assertThat(statusOf(number)).isEqualTo("accepted");
      page.goBack();
      assertThat(page.getByTestId("order-cancel")).isVisible();
      page.getByTestId("order-cancel").click();

      page.getByTestId("cancel-confirm").click();
      String done = "受注 " + number + " を取り消しました。在庫推移の出庫予定からも除きました";
      assertThat(page.getByTestId("cancel-notice")).hasText(done);
      String cancelledAt = cancelledAtOf(number);
      page.reload();

      assertThat(page.getByTestId("cancel-notice")).hasText(done);
      assertThat(cancelledAtOf(number)).isEqualTo(cancelledAt);
      assertThat(statusOf(number)).isEqualTo("cancelled");
    }
  }

  private void openDialogByKeyboard(Page page) {
    page.getByTestId("order-cancel").focus();
    page.keyboard().press("Enter");
    assertThat(page.getByTestId("cancel-dialog")).isVisible();
  }

  /** 一覧か内容を壊している間に「この受注を取り消す」を押し、その故障の文に操作の場所が移ることを確かめる。 */
  private void checkWhile(Page page, String failed, boolean list) {
    Supplier<Object> press =
        () -> {
          page.getByTestId("order-cancel").click();
          assertThat(page.getByTestId(failed)).isVisible();
          return null;
        };
    if (list) {
      whileOrderListBreaks(press);
    } else {
      whileOrderReadingBreaks(press);
    }
    assertThat(Browsers.focused(page)).isEqualTo(failed);
  }

  private void openDialog(Page page, String number) {
    page.navigate(orderAddress(number));
    page.getByTestId("order-cancel").click();
    assertThat(page.getByTestId("cancel-dialog")).isVisible();
  }

  /** 取り消しのフォームの受注番号を書き換える。 */
  private static void changeSent(Page page, String number) {
    page.evaluate(
        "value => document.querySelector('[data-testid=order-cancel-form] input[name=order]').value"
            + " = value",
        number);
  }

  /** 開いた S2 の取り消しのフォームの受注番号を書き換えてから、確かめの POST を送る。 */
  private void sendCheck(Page page, String number, String sentNumber) {
    page.navigate(orderAddress(number));
    page.evaluate(
        "value => document.querySelector('[data-testid=order-cancel-form] input[name=order]').value"
            + " = value",
        sentNumber);
    page.getByTestId("order-cancel").click();
    page.waitForLoadState();
  }

  private void logIn(Page page) {
    page.navigate(url("/staff/login"));
    page.getByTestId("login-name").fill(loginName);
    page.getByTestId("login-password").fill(password);
    page.getByTestId("login-submit").click();
    page.waitForURL(url("/staff/orders"));
  }

  private String orderAddress(String number) {
    return url("/staff/orders?shippingDate=" + shipping + "&order=" + number);
  }

  private String statusOf(String number) {
    return database
        .sql("SELECT status FROM orders WHERE order_number = :number")
        .param("number", number)
        .query(String.class)
        .single();
  }

  private String cancelledAtOf(String number) {
    return database
        .sql("SELECT CAST(cancelled_at AS VARCHAR) FROM orders WHERE order_number = :number")
        .param("number", number)
        .query(String.class)
        .single();
  }

  private String url(String path) {
    return "http://localhost:" + port + path;
  }
}
