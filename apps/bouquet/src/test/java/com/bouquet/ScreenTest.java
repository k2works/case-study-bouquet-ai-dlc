package com.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.screen.Credentials;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HttpBrowser;
import com.bouquet.testing.HttpBrowser.Page;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestShop;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

/** 画面の移り先、入力の残し方、空のときの文章を、HTTP で確かめます（BR1.1、BR4.1、BR4.2、BR5.2、BR6.1、BR6.2）。 */
@Tag("u1")
class ScreenTest extends DatabaseTest {

  private static final String ALERT = "2 か所を直してください。";

  @Autowired private TestAccounts testAccounts;
  @Autowired private TestShop shop;

  @Test
  void ログインしていなければ_作り直した戻り先だけを持ってログインへ進み_ログインの後に注文へ戻る() {
    long bouquetId = shop.bouquet("記念日のバラ", 5000);
    Credentials taro = testAccounts.customer("例 太郎", "taro@example.com");
    HttpBrowser browser = new HttpBrowser(port);

    String login = browser.get("/orders/new?bouquetId=" + bouquetId + "&next=/evil").location();
    String returning = "?return=%2Forders%2Fnew%3FbouquetId%3D" + bouquetId;
    assertThat(login).isEqualTo("/login" + returning);
    Page form = browser.get(login);
    assertThat(form.body()).contains("「記念日のバラ」の注文に進むには、ログインしてください。");
    assertThat(form.body()).contains("href=\"/register" + returning + "\"");

    Page loggedIn =
        browser.post(
            "/login",
            "return",
            form.field("return"),
            "email",
            taro.email(),
            "password",
            taro.password());
    assertThat(loggedIn.location()).isEqualTo("/orders/new?bouquetId=" + bouquetId);
    assertThat(browser.get(loggedIn.location()).body())
        .contains("注文の入力", "記念日のバラ", "5,000 円（税込み）", "例 太郎 さん")
        .contains("事前に登録したクレジットカード", "このサイトの外で当店が行います");
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "https://example.com/", "-1", "1 or 1=1"})
  void 花束の番号でない戻り先は受け付けず_商品一覧を開く(String bouquetId) {
    Credentials taro = testAccounts.customer("例 太郎", "taro@example.com");

    assertThat(
            new HttpBrowser(port)
                .post(
                    "/login",
                    "return",
                    "/orders/new?bouquetId=" + bouquetId,
                    "email",
                    taro.email(),
                    "password",
                    taro.password())
                .location())
        .isEqualTo("/");
  }

  @Test
  void ログインに失敗すると_同じ文章を出し_パスワードだけを空に戻す() {
    testAccounts.customer("例 太郎", "taro@example.com");

    for (String path : new String[] {"/login", "/staff/login"}) {
      Page page =
          new HttpBrowser(port)
              .post(path, "email", "taro@example.com", "password", "chigau-aikotoba");
      assertThat(page.status()).isEqualTo(422);
      assertThat(page.body()).contains("メールアドレスまたはパスワードが違います。", "role=\"alert\"", "<title>誤り：");
      assertThat(page.field("email")).isEqualTo("taro@example.com");
      assertThat(page.field("password")).isEmpty();
    }
  }

  @Test
  void 入力の誤りがあると_入力を残して知らせる() {
    long bouquetId = shop.bouquet("記念日のバラ", 5000);
    HttpBrowser browser = new HttpBrowser(port).withSession(testAccounts.loggedInCustomer());

    Page page =
        browser.post(
            "/orders/confirm?bouquetId=" + bouquetId,
            "shownBouquet",
            "記念日のバラ　5,000 円（税込み）",
            "deliveryDate",
            "2026-12-25",
            "recipientName",
            "例 花子",
            "recipientAddress",
            "");

    assertThat(page.status()).isEqualTo(422);
    assertThat(page.body()).contains(ALERT, "<title>誤り：", "記念日のバラ　5,000 円（税込み）");
    assertThat(page.field("deliveryDate")).isEqualTo("2026-12-25");
    assertThat(page.field("recipientName")).isEqualTo("例 花子");
  }

  @Test
  void 会員登録の誤りでは_重なりだと示し_パスワードだけを空に戻す() {
    testAccounts.customer("例 太郎", "taro@example.com");

    Page page =
        new HttpBrowser(port)
            .post(
                "/register",
                "name",
                "例 次郎",
                "email",
                "taro@example.com",
                "phone",
                "000-0000-0003",
                "password",
                "rei-no-aikotoba");

    assertThat(page.status()).isEqualTo(422);
    assertThat(page.body())
        .contains("1 か所を直してください。", "このメールアドレスは、すでに登録されています。")
        .doesNotContain("例 太郎");
    assertThat(page.field("name")).isEqualTo("例 次郎");
    assertThat(page.field("password")).isEmpty();
  }

  @Test
  void 確認の画面に_入力した内容と支払いの説明を出し_命令のような文字もそのまま見せる() {
    long bouquetId = shop.bouquet("<b>'赤'</b>", 5000);
    HttpBrowser browser = new HttpBrowser(port).withSession(testAccounts.loggedInCustomer());
    String[] entry = TestShop.orderEntry(bouquetId);
    entry[5] = "<script>alert(1)</script>";

    Page page = browser.post("/orders/confirm?bouquetId=" + bouquetId, entry);

    assertThat(page.status()).isEqualTo(200);
    assertThat(page.body())
        .contains("まだ注文は終わっていません", "2026 年 12 月 25 日（金）", "お誕生日おめでとう", "事前に登録した")
        .contains("&lt;script&gt;alert(1)&lt;/script&gt;", "&lt;b&gt;&#39;赤&#39;&lt;/b&gt;")
        .doesNotContain("<script>alert", "<b>'赤'");
  }

  @Test
  void 入力を送らずに確認の画面を開くと_入力の画面へ移る() {
    HttpBrowser browser = new HttpBrowser(port);

    assertThat(browser.get("/orders/confirm?bouquetId=3").location())
        .isEqualTo("/orders/new?bouquetId=3");
    assertThat(browser.get("/orders/confirm").location()).isEqualTo("/");
  }

  @Test
  void ない花束の注文は_見つからない画面になる() {
    HttpBrowser browser = new HttpBrowser(port).withSession(testAccounts.loggedInCustomer());

    Page input = browser.get("/orders/new?bouquetId=999");
    Page confirm = browser.post("/orders/confirm?bouquetId=999", TestShop.orderEntry(999));

    assertThat(input.status()).isEqualTo(404);
    assertThat(confirm.status()).isEqualTo(404);
    assertThat(confirm.body()).contains("ページが見つかりません", "href=\"/\"");
    assertThat(countOf("ordering.order_submission")).isZero();
  }

  @Test
  void 完了の画面に注文の内容を出し_ほかの得意先には見せない() {
    long bouquetId = shop.bouquet("記念日のバラ", 5000);
    HttpBrowser taro = new HttpBrowser(port).withSession(testAccounts.loggedInCustomer());
    Page confirmation =
        taro.post("/orders/confirm?bouquetId=" + bouquetId, TestShop.orderEntry(bouquetId));
    String[] order = TestShop.orderEntry(bouquetId);
    String[] withKey = java.util.Arrays.copyOf(order, order.length + 2);
    withKey[order.length] = "submissionKey";
    withKey[order.length + 1] = confirmation.field("submissionKey");

    Page placed = taro.post("/orders", withKey);

    assertThat(placed.location()).isEqualTo("/orders/00001");
    assertThat(taro.get("/orders/00001").body())
        .contains("ご注文を受け付けました", "00001", "記念日のバラ", "2026 年 12 月 25 日（金）")
        .contains("例 花子", "東京都例区例町 1-2-3", "お誕生日おめでとう");
    HttpBrowser jiro =
        new HttpBrowser(port)
            .withSession(testAccounts.loggedInCustomer("例 次郎", "jiro@example.com"));
    assertThat(jiro.get("/orders/00001").status()).isEqualTo(404);
  }

  @ParameterizedTest
  @CsvSource({"ORDER_CLERK, /staff/orders", "PURCHASER, /staff/items", "FLORIST, /staff/bouquets"})
  void スタッフがログインすると_使える最初の画面を開く(Role role, String first) {
    Credentials staff = testAccounts.staff("staff@example.com", role);

    Page loggedIn =
        new HttpBrowser(port)
            .post("/staff/login", "email", staff.email(), "password", staff.password());

    assertThat(loggedIn.location()).isEqualTo(first);
  }

  @Test
  void 全役割を持つスタッフには受注一覧を開き_役割のないスタッフには使えないことを示す() {
    Credentials all = testAccounts.staff("all@example.com", Role.values());
    Credentials none = testAccounts.staff("none@example.com");

    assertThat(
            new HttpBrowser(port)
                .post("/staff/login", "email", all.email(), "password", all.password())
                .location())
        .isEqualTo("/staff/orders");
    assertThat(
            new HttpBrowser(port)
                .post("/staff/login", "email", none.email(), "password", none.password())
                .body())
        .contains("この画面は使えません");
  }

  @Test
  void メニューに_U1_の_3_つの画面を決まった順に出し_今の画面に印を付ける() {
    Page page = staff(Role.values()).get("/staff/items");

    assertThat(page.body())
        .containsPattern("(?s)<nav.*>受注</a>.*>単品</a>.*>花束</a>.*</nav>")
        .containsPattern("<a[^>]*href=\"/staff/items\"[^>]*aria-current=\"page\"")
        .contains("例 花子 さん");
  }

  @Test
  void 単品も受注もないときは_空であることと次にできることを示す() {
    HttpBrowser browser = staff(Role.values());

    assertThat(browser.get("/staff/orders").body()).contains("受注はまだありません。");
    assertThat(browser.get("/staff/items").body()).contains("単品はまだありません。最初の単品を登録してください。");
    assertThat(browser.get("/staff/bouquets/new").body())
        .contains("先に単品を登録してください。")
        .doesNotContain("保存する");
  }

  @Test
  void 単品と花束を登録すると_登録した名前を知らせる() {
    HttpBrowser browser = staff(Role.values());

    Page item =
        browser.post(
            "/staff/items",
            "name",
            "赤バラ",
            "shelfLifeDays",
            "5",
            "purchaseUnit",
            "10",
            "leadTimeDays",
            "2",
            "supplierName",
            "A 生花");
    assertThat(item.location()).isEqualTo("/staff/items?registered=1");
    assertThat(browser.get(item.location()).body())
        .contains("赤バラを登録しました。", "5 日", "10 本", "2 日", "A 生花");
    Page bouquet =
        browser.post(
            "/staff/bouquets",
            "name",
            "記念日のバラ",
            "price",
            "5000",
            "saleStatus",
            "ON_SALE",
            "itemId",
            "1",
            "quantity",
            "10");
    assertThat(bouquet.location()).isEqualTo("/staff/bouquets?registered=1");
    assertThat(browser.get(bouquet.location()).body()).contains("記念日のバラを登録しました。");
    assertThat(new HttpBrowser(port).get("/").body())
        .contains("記念日のバラ", "5,000 円（税込み）", "写真は準備中です");
  }

  @Test
  void 花束の行を_JavaScript_なしで増減でき_入力は残り_保存はしない() {
    long itemId = shop.item("赤バラ");
    HttpBrowser browser = staff(Role.FLORIST);
    String[] form = {
      "name", "記念日のバラ", "price", "5000", "itemId", String.valueOf(itemId), "quantity", "10"
    };

    Page added = browser.post("/staff/bouquets/rows", with(form, "change", "add"));
    assertThat(rowsOf(added)).isEqualTo(2);
    assertThat(added.field("name")).isEqualTo("記念日のバラ");
    assertThat(added.field("quantity")).isEqualTo("10");

    Page removed = browser.post("/staff/bouquets/rows", with(form, "change", "0"));
    assertThat(rowsOf(removed)).isEqualTo(0);
    assertThat(countOf("catalog.bouquet")).isZero();
  }

  private HttpBrowser staff(Role... roles) {
    SessionToken token = testAccounts.loggedInStaff(roles);
    return new HttpBrowser(port).withSession(token);
  }

  private static long rowsOf(Page page) {
    // JavaScript が行を足すときに使うひな形は、画面に出ないので数えません
    String shown = page.body().replaceAll("(?s)<template.*?</template>", "");
    return shown.split("name=\"quantity\"", -1).length - 1L;
  }

  private static String[] with(String[] form, String name, String value) {
    String[] longer = java.util.Arrays.copyOf(form, form.length + 2);
    longer[form.length] = name;
    longer[form.length + 1] = value;
    return longer;
  }
}
