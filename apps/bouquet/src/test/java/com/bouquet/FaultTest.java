package com.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.screen.AccountsScreen;
import com.bouquet.accounts.screen.LoginTicket;
import com.bouquet.catalog.screen.BouquetRegistration;
import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.BrokenInsert;
import com.bouquet.testing.Concurrently;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HttpBrowser;
import com.bouquet.testing.HttpBrowser.Page;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestShop;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** 途中の失敗、同時の登録、故障の見せ方とログを確かめます（NFR8.1、NFR8.2、BR1.2、BR1.5、NFR10.1、NFR10.2）。 */
@Tag("u1")
@ExtendWith(OutputCaptureExtension.class)
class FaultTest extends DatabaseTest {

  private static final Pattern INQUIRY_NUMBER = Pattern.compile("問い合わせ番号：<b>([0-9a-z]{8})</b>");

  @Autowired private AccountsScreen accounts;
  @Autowired private CatalogScreen catalog;
  @Autowired private TestAccounts testAccounts;
  @Autowired private TestShop shop;

  @Test
  void 会員登録の途中で失敗すると_アカウントも残らず_前のログインも消えない() {
    SessionToken token = testAccounts.loggedInStaff(Role.FLORIST);

    try (var _ = new BrokenInsert(jdbc, "accounts.login_session", "true")) {
      assertThat(
              accounts.registerCustomer(
                  token, testAccounts.registration("例 太郎", "taro@example.com")))
          .isEqualTo(Result.failed());
    }

    assertThat(countOf("accounts.customer")).isZero();
    assertThat(accounts.currentOperator(token)).isInstanceOf(Result.Ok.class);
  }

  @Test
  void 花束の構成の途中で失敗すると_花束も残らない() {
    SessionToken token = testAccounts.loggedInStaff(Role.FLORIST);
    BouquetRegistration registration =
        new BouquetRegistration(
            "記念日のバラ",
            "5000",
            "ON_SALE",
            List.of(
                new BouquetRegistration.Line(String.valueOf(shop.item("赤バラ")), "10"),
                new BouquetRegistration.Line(String.valueOf(shop.item("カスミソウ")), "3")));

    try (var _ = new BrokenInsert(jdbc, "catalog.bouquet_component", "new.line_no = 1")) {
      assertThat(catalog.registerBouquet(token, registration)).isEqualTo(Result.failed());
    }

    assertThat(countOf("catalog.bouquet")).isZero();
    assertThat(countOf("catalog.bouquet_component")).isZero();
  }

  @Test
  void 受注の構成で失敗すると_受注は残らず_確認の画面からもう一度確定できる(CapturedOutput output) {
    long bouquetId = shop.bouquet("記念日のバラ", 5000);
    HttpBrowser browser = new HttpBrowser(port).withSession(testAccounts.loggedInCustomer());
    Page confirmation =
        browser.post("/orders/confirm?bouquetId=" + bouquetId, TestShop.orderEntry(bouquetId));

    Page failed;
    try (var _ = new BrokenInsert(jdbc, "ordering.customer_order_component", "true")) {
      failed = browser.post("/orders", hiddenFieldsOf(confirmation));
    }

    assertThat(failed.status()).isEqualTo(500);
    assertThat(failed.body())
        .contains("注文の確認", "保存できませんでした。もう一度お試しください。", "記念日のバラ", "東京都例区例町 1-2-3");
    assertThat(countOf("ordering.customer_order")).isZero();
    assertFaultLoggedOnce(output, failed, "ordering.placeWebOrder");

    assertThat(browser.post("/orders", hiddenFieldsOf(failed)).location()).startsWith("/orders/");
    assertThat(countOf("ordering.customer_order")).isEqualTo(1);
  }

  @Test
  void 単品と花束の保存に失敗すると_入力を残して_同じ画面を出す() {
    long itemId = shop.item("赤バラ");
    HttpBrowser browser =
        new HttpBrowser(port).withSession(testAccounts.loggedInStaff(Role.values()));

    try (var _ = new BrokenInsert(jdbc, "catalog.item", "true")) {
      Page page =
          browser.post(
              "/staff/items",
              "name",
              "カスミソウ",
              "shelfLifeDays",
              "7",
              "purchaseUnit",
              "20",
              "leadTimeDays",
              "3",
              "supplierName",
              "B 園芸");
      assertThat(page.status()).isEqualTo(500);
      assertThat(page.body()).contains("保存できませんでした。もう一度お試しください。");
      assertThat(page.field("name")).isEqualTo("カスミソウ");
      assertThat(page.field("supplierName")).isEqualTo("B 園芸");
    }
    try (var _ = new BrokenInsert(jdbc, "catalog.bouquet", "true")) {
      Page page =
          browser.post(
              "/staff/bouquets",
              "name",
              "記念日のバラ",
              "price",
              "5000",
              "saleStatus",
              "ON_SALE",
              "itemId",
              String.valueOf(itemId),
              "quantity",
              "10",
              "choices",
              itemId + " 赤バラ");
      assertThat(page.status()).isEqualTo(500);
      assertThat(page.field("name")).isEqualTo("記念日のバラ");
      assertThat(page.field("quantity")).isEqualTo("10");
      assertThat(page.body())
          .containsPattern(
              "<option\\s+value=\"" + itemId + "\"\\s+selected=\"selected\"\\s*>赤バラ</option>");
    }
  }

  @Test
  void 同じメールアドレスを同時に登録すると_1_つだけ成功し_ほかは重なりとして断る() throws InterruptedException {
    List<Result<LoginTicket>> results =
        Concurrently.run(
            5,
            () ->
                accounts.registerCustomer(
                    SessionToken.NONE, testAccounts.registration("例 太郎", "taro@example.com")));

    assertThat(results).filteredOn(Result.Ok.class::isInstance).hasSize(1);
    assertThat(results)
        .filteredOn(result -> !(result instanceof Result.Ok))
        .hasSize(4)
        .containsOnly(Result.invalid(List.of(new FieldError("email", FieldReason.DUPLICATE))));
    assertThat(countOf("accounts.customer")).isEqualTo(1);
  }

  @Test
  void 表示に失敗すると_問い合わせ番号のある失敗の画面を出し_ログに_1_回だけ残す(CapturedOutput output) {
    jdbc.execute("alter table catalog.bouquet rename to bouquet_moved");
    Page page;
    try {
      page = new HttpBrowser(port).get("/");
    } finally {
      jdbc.execute("alter table catalog.bouquet_moved rename to bouquet");
    }

    assertThat(page.status()).isEqualTo(500);
    assertThat(page.body()).contains("表示できませんでした", "もう一度読み込む", "電話", "00-0000-0000");
    assertFaultLoggedOnce(output, page, "catalog.onSaleBouquets");
  }

  @Test
  void 問い合わせ番号は毎回違い_ブラウザーが送ったものは使わない() {
    jdbc.execute("alter table catalog.bouquet rename to bouquet_moved");
    try {
      HttpBrowser browser = new HttpBrowser(port);
      String first = inquiryNumberOf(browser.get("/"));
      String second = inquiryNumberOf(browser.get("/"));

      assertThat(second).isNotEqualTo(first);
    } finally {
      jdbc.execute("alter table catalog.bouquet_moved rename to bouquet");
    }
  }

  /** 確認の画面の、隠れた欄の名前と値です。 */
  private static String[] hiddenFieldsOf(Page page) {
    return Pattern.compile("<input type=\"hidden\" name=\"([^\"]+)\" value=\"([^\"]*)\"")
        .matcher(page.body())
        .results()
        .filter(input -> !input.group(1).equals(HttpBrowser.CSRF_FIELD))
        .flatMap(input -> java.util.stream.Stream.of(input.group(1), input.group(2)))
        .toArray(String[]::new);
  }

  private static void assertFaultLoggedOnce(CapturedOutput output, Page page, String operation) {
    List<String> faults =
        output.getAll().lines().filter(line -> line.contains("kind=fault")).toList();
    assertThat(faults).hasSize(1);
    assertThat(faults.getFirst())
        .contains("operation=" + operation)
        .contains("requestId=" + inquiryNumberOf(page))
        .doesNotContain("こわしました");
  }

  private static String inquiryNumberOf(Page page) {
    Matcher number = INQUIRY_NUMBER.matcher(page.body());
    assertThat(number.find()).as("問い合わせ番号がある").isTrue();
    return number.group(1);
  }
}
