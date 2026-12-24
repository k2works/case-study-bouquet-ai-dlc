package com.bouquet.projection;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.shared.Role;
import com.bouquet.testing.Concurrently;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HttpBrowser;
import com.bouquet.testing.HttpBrowser.Page;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestShop;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** 在庫推移の画面のアドレス、見出し、メニュー、断り、ログを確かめます（NFR5.35〜NFR5.38、NFR6.17〜NFR6.19、NFR10.23〜NFR10.25）。 */
@Tag("u6")
@ExtendWith(OutputCaptureExtension.class)
class ProjectionAddressTest extends DatabaseTest {

  private static final String ADDRESS = "/staff/projection";

  @Autowired private TestAccounts accounts;
  @Autowired private TestShop shop;

  private long item;

  @BeforeEach
  void 単品と在庫と受注を用意する() {
    item = shop.item("赤バラ");
    ProjectionScenes.stock(jdbc, item, "2026-12-21");
    ProjectionScenes.lot(jdbc, item, "2026-12-20", 30);
    ProjectionScenes.order(jdbc, item, "2026-12-22", 7, false);
  }

  private HttpBrowser as(Role... roles) {
    return new HttpBrowser(port).withSession(accounts.loggedInStaff(roles));
  }

  @Test
  void 仕入スタッフも受注スタッフも開け_メニューに在庫推移が出る() {
    for (Role role : new Role[] {Role.PURCHASER, Role.ORDER_CLERK}) {
      Page page = as(role).get(ADDRESS);

      assertThat(page.status()).as(role.name()).isEqualTo(200);
      assertThat(page.body()).contains("data-testid=\"menu-S-07\"").contains("在庫推移");
    }
  }

  @Test
  void S_06_へのボタンは_仕入スタッフだけに出る() {
    Page purchaser = as(Role.PURCHASER).get(ADDRESS + "?itemId=" + item);
    Page clerk = as(Role.ORDER_CLERK).get(ADDRESS + "?itemId=" + item);

    assertThat(purchaser.body()).contains("data-testid=\"enter-stock\"");
    assertThat(clerk.body()).doesNotContain("data-testid=\"enter-stock\"");
  }

  @Test
  void 受注スタッフが数えていない単品を開くと_仕入スタッフに頼む案内が出る() {
    long uncounted = shop.item("かすみ草");

    Page clerk = as(Role.ORDER_CLERK).get(ADDRESS + "?itemId=" + uncounted);
    Page purchaser = as(Role.PURCHASER).get(ADDRESS + "?itemId=" + uncounted);

    assertThat(clerk.body())
        .contains("仕入スタッフに入力を頼んでください")
        .doesNotContain("data-testid=\"enter-stock\"");
    assertThat(purchaser.body()).contains("data-testid=\"enter-stock\"");
  }

  @Test
  void 在庫の使えない役割は_使えない画面と同じ形で断られ_ログインなしはログインへ移る() {
    Page florist = as(Role.FLORIST).get(ADDRESS);
    Page nobody = new HttpBrowser(port).get(ADDRESS);

    assertThat(florist.status()).isEqualTo(403);
    assertThat(florist.body()).contains("この画面は使えません").doesNotContain("data-testid=\"projection\"");
    assertThat(nobody.status()).isEqualTo(302);
    assertThat(nobody.location()).contains("/staff/login");
  }

  @Test
  void 悪い単品の番号は_どれも同じ_404_になる() {
    HttpBrowser browser = as(Role.PURCHASER);

    for (String bad : List.of("999", "abc", "99999999999999999999999", "-1", "0")) {
      Page page = browser.get(ADDRESS + "?itemId=" + bad);
      assertThat(page.status()).as(bad).isEqualTo(404);
      assertThat(page.body()).as(bad).doesNotContain(bad.length() > 3 ? bad : "あいうえお");
    }
  }

  @Test
  void POST_は受け付けない() {
    HttpBrowser browser = as(Role.PURCHASER);
    browser.get(ADDRESS);

    assertThat(browser.post(ADDRESS, "itemId", String.valueOf(item)).status()).isEqualTo(404);
  }

  @Test
  void 応答に_注文番号_得意先_届け先_更新した人の氏名がなく_アドレスは単品の番号だけで_ブラウザーに残さない() {
    Page page = as(Role.PURCHASER).get(ADDRESS + "?itemId=" + item);

    assertThat(page.status()).isEqualTo(200);
    assertThat(page.body())
        .doesNotContain("例 太郎")
        .doesNotContain("東京都例区")
        .doesNotContain("000-0000-0002")
        .doesNotContain("おめでとう")
        .doesNotContain("更新者 花子")
        .doesNotContainPattern("注文番号|受注 ?\\d");
    assertThat(page.headers().allValues("Cache-Control")).containsExactly("no-store");
    assertThat(page.body())
        .containsPattern("name=\"itemId\"")
        .doesNotContain("order=")
        .doesNotContain("orderNumber");
  }

  @Test
  void 開けたときはログを残さず_断りは理由の名前だけで残し_故障には入れない(CapturedOutput output) {
    HttpBrowser browser = as(Role.PURCHASER);

    browser.get(ADDRESS + "?itemId=" + item);
    assertThat(output.getAll()).doesNotContain("projection.open");

    browser.get(ADDRESS + "?itemId=999");
    assertThat(output.getAll())
        .contains("kind=refusal operation=projection.open reason=NOT_FOUND")
        .doesNotContain("kind=fault");
  }

  @Test
  void 想定外のエラーのログに_個人情報が入らない(CapturedOutput output) {
    HttpBrowser browser = as(Role.PURCHASER);
    jdbc.execute("alter table ordering.customer_order_component rename to component_broken");
    try {
      Page page = browser.get(ADDRESS + "?itemId=" + item);
      assertThat(page.status()).isEqualTo(500);
      assertThat(page.body()).contains("表示できませんでした").doesNotContain("例 太郎");
    } finally {
      jdbc.execute("alter table ordering.component_broken rename to customer_order_component");
    }

    assertThat(output.getAll())
        .contains("kind=fault operation=projection.open")
        .doesNotContain("例 太郎")
        .doesNotContain("例 花子");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {"catalog.item", "inventory.item_stock", "ordering.customer_order_component"})
  void 単品_在庫_受注のどれかが読めないときは_専用の文章を出し_途中までの表は出さない_NFR8_56(String table) {
    String name = table.substring(table.indexOf('.') + 1);
    String schema = table.substring(0, table.indexOf('.'));
    HttpBrowser browser = as(Role.PURCHASER);
    jdbc.execute("alter table " + table + " rename to broken_" + name);
    try {
      Page page = browser.get(ADDRESS + "?itemId=" + item);

      assertThat(page.status()).as(table).isEqualTo(500);
      assertThat(page.body())
          .as(table)
          .contains("在庫推移を表示できませんでした。もう一度お試しください。", "もう一度読み込む")
          .doesNotContain("data-testid=\"projection-table\"", "data-testid=\"day-row\"");
    } finally {
      jdbc.execute("alter table " + schema + ".broken_" + name + " rename to " + name);
    }
  }

  @Test
  void 同時に_20_回開いても_接続待ちで失敗しない() throws Exception {
    HttpBrowser browser = as(Role.PURCHASER);
    String address = ADDRESS + "?itemId=" + item;

    List<Integer> statuses = Concurrently.run(20, () -> browser.get(address).status());

    assertThat(statuses).hasSize(20).containsOnly(200);
  }
}
