package com.bouquet.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.shared.Role;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HttpBrowser;
import com.bouquet.testing.HttpBrowser.Page;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestShop;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 在庫と入荷予定の画面のアドレス、見出し、表示を確かめます（NFR5.30〜NFR5.34、NFR6.14、NFR6.16、BR24.5、BR24.6、BR26.1、BR27.1）。
 *
 * <p>許可の表との過不足は、PermissionTableTest が確かめます。
 */
@Tag("u5")
class InventoryAddressTest extends DatabaseTest {

  private static final Pattern STOCK_LINK = Pattern.compile("href=\"(/staff/inventory[^\"]*)\"");
  private static final Pattern ONLY_NUMBER = Pattern.compile("/staff/inventory/\\d+");

  @Autowired private TestAccounts testAccounts;
  @Autowired private TestShop shop;

  private HttpBrowser browser;
  private long item;

  @BeforeEach
  void 仕入スタッフが開く() {
    browser = new HttpBrowser(port).withSession(testAccounts.loggedInStaff(Role.PURCHASER));
    item = shop.item("赤バラ");
  }

  private Page save(HttpBrowser by, String version, String countedOn, String lotDate) {
    return by.post(
        "/staff/inventory/" + item,
        "version",
        version,
        "countedOn",
        countedOn,
        "lotArrivedOn",
        lotDate,
        "lotQuantity",
        lotDate.isEmpty() ? "" : "30",
        "arrivalId",
        "",
        "arrivalDate",
        "2026-12-25",
        "arrivalQuantity",
        "10");
  }

  @Test
  void 使える最後の日を求める_GET_は_仕入スタッフだけに日付の文字を返し_誤りは断る() {
    Page ok = browser.get("/staff/inventory/" + item + "/usable-until?arrivedOn=2026-12-16");
    Page bad = browser.get("/staff/inventory/" + item + "/usable-until?arrivedOn=" + "あ");
    Page unknown = browser.get("/staff/inventory/999/usable-until?arrivedOn=2026-12-16");

    assertThat(ok.status()).isEqualTo(200);
    assertThat(ok.body()).isEqualTo("2026/12/21（月）");
    assertThat(ok.headers().allValues("Cache-Control")).containsExactly("no-store");
    assertThat(bad.status()).isEqualTo(422);
    assertThat(bad.body()).isNotBlank().doesNotContain("あ");
    assertThat(unknown.status()).isEqualTo(404);
  }

  @Test
  void 保存は_POST_だけで_CSRF_の印がなければ_403_になり何も保存しない() {
    browser.get("/staff/inventory/" + item);
    String body =
        HttpBrowser.form("version", "0", "countedOn", "2026-12-21", "lotArrivedOn", "2026-12-18");

    for (String csrf : new String[] {"", "&_csrf=", "&_csrf=chigau"}) {
      assertThat(browser.postRaw("/staff/inventory/" + item, body + csrf).status()).isEqualTo(403);
    }
    assertThat(countOf("inventory.item_stock")).isZero();
  }

  @Test
  void 画面の応答は_どれもブラウザーに残さない() {
    Page list = browser.get("/staff/inventory");
    Page chosen = browser.get("/staff/inventory/" + item);
    Page refused = save(browser, "0", "2026-12-21", "あ");
    Page saved = save(browser, "0", "2026-12-21", "");

    for (Page page : new Page[] {list, chosen, refused, saved}) {
      assertThat(page.headers().allValues("Cache-Control")).containsExactly("no-store");
    }
  }

  @Test
  void 単品の選択は_番号だけのアドレスで_名前も日付も付けない() {
    shop.item("カスミソウ");

    Page list = browser.get("/staff/inventory");

    assertThat(STOCK_LINK.matcher(list.body()).results().map(MatchResult::group).toList())
        .isNotEmpty();
    // メニューへのリンクを除く、単品の選択のリンクは、番号だけ
    assertThat(
            STOCK_LINK
                .matcher(list.body())
                .results()
                .map(m -> m.group(1))
                .filter(link -> !link.equals("/staff/inventory")))
        .isNotEmpty()
        .allSatisfy(link -> assertThat(link).matches(ONLY_NUMBER));
  }

  @Test
  void 作り変えた文字は_文字として出し_メールアドレスなどは出さない() {
    shop.item("<b>白い</b>&バラ");

    Page list = browser.get("/staff/inventory");

    assertThat(list.body())
        .contains("&lt;b&gt;白い&lt;/b&gt;&amp;バラ")
        .doesNotContain("<b>白い</b>")
        .doesNotContain("@example.com");
  }

  @Test
  void 保存すると_同じ単品の画面へ移り_保存した人と時刻を出す() {
    Page saved = save(browser, "0", "2026-12-21", "2026-12-18");

    assertThat(saved.status()).isEqualTo(302);
    assertThat(saved.location()).isEqualTo("/staff/inventory/" + item + "?saved=1");
    Page opened = browser.get(saved.location());
    assertThat(opened.body())
        .contains("保存しました。", "最後の更新：2026/12/21 10:00", "例 花子", "2026/12/23（水）");
    assertThat(browser.get("/staff/inventory/" + item).body()).doesNotContain("保存しました。");
  }

  @Test
  void 数えていない単品と_数えた日が今日でない単品に_今日は未入力の印を付ける() {
    long counted = shop.item("カスミソウ");
    browser.post("/staff/inventory/" + counted, "version", "0", "countedOn", "2026-12-21");
    long older = shop.item("ひまわり");
    browser.post("/staff/inventory/" + older, "version", "0", "countedOn", "2026-12-20");

    String list = browser.get("/staff/inventory").body();

    assertThat(marks(list, "赤バラ")).isTrue();
    assertThat(marks(list, "カスミソウ")).isFalse();
    assertThat(marks(list, "ひまわり")).isTrue();
  }

  private static boolean marks(String body, String name) {
    return Pattern.compile(
            "data-testid=\"stock-item\"[^>]*>(?:(?!</li>).)*?" + name + "(?:(?!</li>).)*?</li>",
            Pattern.DOTALL)
        .matcher(body)
        .results()
        .anyMatch(m -> m.group().contains("今日は未入力"));
  }

  @Test
  void 先に更新されていたら_422_で断り_入力を残し_更新した人と時刻と最新の内容を見るボタンを出す() {
    HttpBrowser other =
        new HttpBrowser(port).withSession(testAccounts.loggedInStaff(Role.PURCHASER));
    browser.get("/staff/inventory/" + item);
    save(other, "0", "2026-12-21", "2026-12-18");

    Page refused = save(browser, "0", "2026-12-21", "2026-12-17");

    assertThat(refused.status()).isEqualTo(422);
    assertThat(refused.body())
        .contains("ほかの人が先に更新しました。", "2026/12/21 10:00 に 例 花子 さんが先に更新しました。")
        .contains("value=\"2026-12-17\"")
        .contains("data-testid=\"latest\"");
    assertThat(refused.field("version")).isEqualTo("0");
  }

  @Test
  void 最新の内容を見ると_入力欄は最新になり_自分の入力は直せない参考として残る() {
    HttpBrowser other =
        new HttpBrowser(port).withSession(testAccounts.loggedInStaff(Role.PURCHASER));
    save(other, "0", "2026-12-21", "2026-12-18");

    Page latest =
        browser.post(
            "/staff/inventory/" + item + "/latest",
            "version",
            "0",
            "countedOn",
            "2026-12-20",
            "lotArrivedOn",
            "2026-12-17",
            "lotQuantity",
            "12");

    assertThat(latest.status()).isEqualTo(200);
    assertThat(latest.field("version")).isEqualTo("1");
    assertThat(latest.field("countedOn")).isEqualTo("2026-12-21");
    assertThat(latest.body())
        .contains("data-testid=\"reference\"", "保存されていません", "2026/12/20", "2026/12/17", "12 本")
        .doesNotContain("value=\"2026-12-17\"");
    assertThat(countOf("inventory.stock_lot")).isEqualTo(1);
  }

  @Test
  void 行の足し外しは_何も保存せず_入力を残して画面を作り直す() {
    Page added =
        browser.post(
            "/staff/inventory/" + item + "/rows",
            "change",
            "add-lot",
            "version",
            "0",
            "countedOn",
            "2026-12-21",
            "lotArrivedOn",
            "2026-12-18",
            "lotQuantity",
            "30");

    assertThat(added.status()).isEqualTo(200);
    assertThat(added.body()).contains("value=\"2026-12-18\"");
    // JavaScript で足す行のひな形（template の中）は数えない
    String shown = added.body().substring(0, added.body().indexOf("<template data-stock-template"));
    assertThat(Pattern.compile("data-testid=\"lot-row\"").matcher(shown).results().count())
        .isEqualTo(2);
    assertThat(countOf("inventory.item_stock")).isZero();
  }

  @Test
  void ない単品と形の違う番号は_ページが見つかりません() {
    assertThat(browser.get("/staff/inventory/999").status()).isEqualTo(404);
    assertThat(browser.get("/staff/inventory/abc").status()).isEqualTo(404);
  }
}
