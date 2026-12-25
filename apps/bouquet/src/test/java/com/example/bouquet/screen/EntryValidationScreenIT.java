package com.example.bouquet.screen;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.RunningApp;
import com.example.bouquet.bootstrap.StaffSeed;
import com.example.bouquet.ordering.OrderInputExamples;
import com.example.bouquet.ordering.OrderInputExamples.Expected;
import com.example.bouquet.ordering.OrderInputExamples.Row;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("u4")
@DisplayName("画面での入力の確かめ（SD24 の比べ方 (3)、NFR7.20、NFR1.16）")
class EntryValidationScreenIT {

  /** 表の欄の名前と、画面の部品の data-testid。 */
  private static final Map<String, String> TEST_IDS =
      Map.of(
          "deliveryDate", "delivery-date",
          "recipient.name", "recipient-name",
          "recipient.address", "recipient-address",
          "recipient.phone", "recipient-phone",
          "message", "message",
          "customer.name", "customer-name",
          "customer.phone", "customer-phone",
          "customer.email", "customer-email");

  @TempDir Path varDir;

  private RunningApp app;
  private final List<String> problems = new ArrayList<>();

  @AfterEach
  void stopApp() {
    if (app != null) {
      app.close();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("例の表の both の行を本当の C2 に入れると、誤りの種類と文が表と同じで、誤りがあれば送らず、なければ 1 回送って C3 に進む")
  void matchesExampleTable(String channel) {
    start();
    List<Row> rows =
        OrderInputExamples.load(LocalDate.now(ZoneId.of("Asia/Tokyo"))).stream()
            .filter(Row::onScreen)
            .toList();
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = open(browsers);
      String entry = entryAddress(page);
      AtomicInteger sent = new AtomicInteger();
      page.onRequest(request -> {
        if (request.method().equals("POST") && request.url().endsWith("/order/confirm")) {
          sent.incrementAndGet();
        }
      });

      for (Row row : rows) {
        page.navigate(entry);
        fill(page, row);
        int before = sent.get();
        page.getByTestId("order-confirm").click();

        if (row.expected().isEmpty()) {
          assertThat(page.locator("h1")).hasText("内容を確認する");
          assertThat(sent.get() - before).as(row.id()).isEqualTo(1);
        } else {
          assertThat(page.getByTestId("error-list")).isVisible();
          assertThat(shownErrors(page)).as(row.id()).isEqualTo(expectedErrors(row));
          assertThat(sent.get() - before).as(row.id()).isZero();
          assertThat(page.locator("h1")).hasText("注文の内容を入力する");
        }
      }
      assertThat(problems).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("誤りを示した欄を直して Tab で離れると、その欄の文と一覧の項目が消え、見出しの数が変わる")
  void clearsFixedField(String channel) {
    start();
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = open(browsers);
      page.navigate(entryAddress(page));
      page.getByTestId("order-confirm").click();
      Locator list = page.getByTestId("error-list");
      assertThat(list.getByRole(AriaRole.LINK)).hasCount(6);
      assertThat(list.locator("h2")).hasText("6 か所を直してください");
      assertThat(page.getByTestId("recipient-name")).hasAttribute("aria-invalid", "true");

      page.getByTestId("recipient-name").fill("見本 一郎");
      page.keyboard().press("Tab");

      assertThat(page.locator("#recipientName-error")).hasCount(0);
      assertThat(list.getByRole(AriaRole.LINK)).hasCount(5);
      assertThat(list.locator("a[href='#recipientName']")).hasCount(0);
      assertThat(list.locator("h2")).hasText("5 か所を直してください");
      assertThat(page.getByTestId("recipient-name")).not().hasAttribute("aria-invalid", "true");
      assertThat(problems).isEmpty();
    }
  }

  private void start() {
    StaffSeed.insertSampleData(varDir);
    app = RunningApp.start(varDir, RunningApp.freePort());
  }

  private Page open(Browsers browsers) {
    Page page = browsers.newPage(1280);
    page.onConsoleMessage(message -> {
      if (message.type().equals("error")) {
        problems.add(message.text());
      }
    });
    page.navigate(app.url("/"));
    return page;
  }

  private static String entryAddress(Page page) {
    page.getByTestId("bouquet-order").first().click();
    assertThat(page.locator("h1")).hasText("注文の内容を入力する");
    return page.url();
  }

  private static void fill(Page page, Row row) {
    for (String field : OrderInputExamples.FIELDS) {
      Locator control = page.getByTestId(TEST_IDS.get(field));
      String value = row.values().get(field);
      if (field.equals("deliveryDate")) {
        control.selectOption(value);
      } else {
        control.fill(value);
      }
    }
  }

  /** 欄の下に示した誤り。欄の名前、種類、文の組を、画面の順に並べる。 */
  private static List<String> shownErrors(Page page) {
    List<String> shown = new ArrayList<>();
    Locator errors = page.locator("main .field-error");
    for (int i = 0; i < errors.count(); i++) {
      Locator error = errors.nth(i);
      shown.add(
          error.getAttribute("id").replace("-error", "")
              + " "
              + error.getAttribute("data-error-kind")
              + " "
              + error.textContent());
    }
    return shown;
  }

  private static List<String> expectedErrors(Row row) {
    List<String> expected = new ArrayList<>();
    for (Expected error : row.expected()) {
      expected.add(
          screenId(error.field())
              + " "
              + error.kind()
              + " 誤り："
              + row.messages().get(error.field()));
    }
    return expected;
  }

  /** 欄の名前（recipient.name）を、画面の id（recipientName）にする。 */
  private static String screenId(String field) {
    int dot = field.indexOf('.');
    if (dot < 0) {
      return field;
    }
    return field.substring(0, dot)
        + Character.toUpperCase(field.charAt(dot + 1))
        + field.substring(dot + 2);
  }
}
