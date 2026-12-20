package com.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.shared.Role;
import com.bouquet.testing.BrokenInsert;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HttpBrowser;
import com.bouquet.testing.HttpBrowser.Page;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestShop;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

/** 商品の管理の画面を、HTTP で確かめます（BR13.1〜BR16.3、NFR2.10、NFR5.14〜NFR5.20、NFR9.4）。 */
@Tag("u3")
class ProductScreenTest extends DatabaseTest {

  private static final List<String> GETS =
      List.of("/staff/items/%s/edit", "/staff/bouquets/%s/edit");
  private static final List<String> POSTS =
      List.of(
          "/staff/items/%s",
          "/staff/bouquets/%s", "/staff/bouquets/%s/rows", "/staff/bouquets/%s/sale-status");

  @Autowired private TestAccounts testAccounts;
  @Autowired private TestShop shop;

  // ---- 許可 ----

  @ParameterizedTest
  @CsvSource({"true,", "false, ORDER_CLERK"})
  void 使えない人には_ある番号でも_ない番号でも_壊れた番号でも_同じ応答を返す(boolean customer, Role role) {
    shop.bouquet("himitsu-hanataba", 3000);
    HttpBrowser browser =
        customer ? new HttpBrowser(port).withSession(testAccounts.loggedInCustomer()) : staff(role);

    for (String id : List.of("1", "999", "kowareta")) {
      Stream.concat(
              GETS.stream().map(path -> browser.get(path.formatted(id))),
              POSTS.stream()
                  .map(path -> browser.post(path.formatted(id), "name", "x", "revision", "1")))
          .forEach(page -> {
            assertThat(page.status()).isEqualTo(customer ? 302 : 403);
            assertThat(page.location()).startsWith(customer ? "/staff/login" : "");
            assertThat(page.body()).doesNotContain("himitsu-hanataba", "見つかりません");
          });
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"999", "0", "kowareta", "1%20or%201=1"})
  void 使える人には_ない番号も壊れた番号も_見つからない画面になる(String id) {
    HttpBrowser browser = staff(Role.values());

    GETS.forEach(
        path -> assertThat(browser.get(path.formatted(id)).status()).as(path).isEqualTo(404));
    POSTS.forEach(path ->
        assertThat(browser.post(path.formatted(id), "saleStatus", "STOPPED").status())
            .as(path)
            .isEqualTo(404));
  }

  @Test
  void 開くだけでは変わらず_印のない送信は断る() {
    shop.bouquet("春の花束", 3000);
    HttpBrowser browser = staff(Role.values());
    List<String> before = rows();

    for (String path : POSTS) {
      String address = path.formatted(1);
      assertThat(browser.get(address + "?saleStatus=STOPPED").status()).as(path).isIn(404, 405);
      assertThat(browser.postRaw(address, "saleStatus=STOPPED").status()).as(path).isEqualTo(403);
    }

    assertThat(rows()).isEqualTo(before);
  }

  // ---- 単品 ----

  @Test
  void 単品を直すと_一覧を開いて保存したことを知らせる() {
    shop.item("赤バラ");
    HttpBrowser browser = staff(Role.PURCHASER);

    Page form = browser.get("/staff/items/1/edit");
    assertThat(form.body())
        .contains("<h1>単品を直す</h1>", "品質維持日数とリードタイムを変えると、今ある在庫と、これから受ける注文に反映します。")
        .contains("受付済みの注文の日付は変わりません。")
        .containsPattern("<a[^>]*href=\"/staff/items\"[^>]*>やめる</a>")
        .doesNotContain("削除");
    assertThat(form.field("revision")).isEqualTo("1");
    assertThat(form.field("leadTimeDays")).isEqualTo("2");

    Page saved = browser.post("/staff/items/1", item("白バラ", "1"));
    assertThat(saved.location()).isEqualTo("/staff/items?saved=1");
    assertThat(browser.get(saved.location()).body())
        .contains("白バラを保存しました。", "aria-label=\"白バラを直す\"")
        .containsPattern("href=\"/staff/items/1/edit\"");
  }

  @Test
  void 単品の誤りは_登録でも修正でも_欄の下に理由を出し_入力と更新の回数を残す() {
    shop.item("赤バラ");
    shop.item("ひまわり");
    HttpBrowser browser = staff(Role.PURCHASER);

    for (String address : List.of("/staff/items", "/staff/items/2")) {
      String[] input = item("赤バラ", "1");
      input[5] = "0"; // 購入単位
      Page page = browser.post(address, input);

      assertThat(page.status()).isEqualTo(422);
      assertThat(page.body())
          .contains("2 か所を直してください。", "同じ名前の単品が、すでに登録されています。", "1 以上の整数を入力してください。")
          .contains("<title>誤り：")
          .containsPattern("<input(?=[^>]*id=\"name\")(?=[^>]*aria-describedby=\"name-error\")");
      assertThat(page.field("name")).isEqualTo("赤バラ");
      assertThat(page.field("purchaseUnit")).isEqualTo("0");
    }
    assertThat(browser.post("/staff/items/2", item("", "1")).field("revision")).isEqualTo("1");
  }

  // ---- 花束 ----

  @Test
  void 花束の一覧は_販売停止も含めて_使う単品と状態と操作を出す() {
    shop.bouquet("春の花束", 3000);
    shop.bouquet("夏の花束", 1234567);
    HttpBrowser browser = staff(Role.FLORIST);

    Page stopped = browser.post("/staff/bouquets/1/sale-status", "saleStatus", "STOPPED");
    assertThat(stopped.location()).isEqualTo("/staff/bouquets?stopped=1");
    Page list = browser.get(stopped.location());

    assertThat(list.body())
        .contains("春の花束の販売を止めました。", "2 件。販売停止の花束も表示します", "春の花束の花材 10", "1,234,567 円")
        .contains("aria-label=\"春の花束を直す\"", "aria-label=\"春の花束を販売中に戻す\"")
        .contains("aria-label=\"夏の花束の販売を止める\"")
        .doesNotContain("削除");
    assertThat(new HttpBrowser(port).get("/").body()).contains("夏の花束").doesNotContain("春の花束");

    Page resumed = browser.post("/staff/bouquets/1/sale-status", "saleStatus", "ON_SALE");
    assertThat(resumed.location()).isEqualTo("/staff/bouquets?resumed=1");
    assertThat(browser.get(resumed.location()).body()).contains("春の花束を販売中に戻しました。");
  }

  @Test
  void 花束がなければ_スタッフにも得意先にも_次にすることを示す() {
    assertThat(staff(Role.FLORIST).get("/staff/bouquets").body())
        .contains("花束はまだありません。先に単品を登録し、その後に花束を登録してください。", "花束を登録する");
    assertThat(new HttpBrowser(port).get("/").body()).contains("現在、注文できる花束がありません。");
  }

  @Test
  void 花束を直すと_一覧を開いて保存したことを知らせる() {
    shop.bouquet("春の花束", 3000);
    HttpBrowser browser = staff(Role.FLORIST);

    Page form = browser.get("/staff/bouquets/1/edit");
    assertThat(form.body()).contains("<h1>花束を直す</h1>").doesNotContain("削除");
    assertThat(form.field("name")).isEqualTo("春の花束");
    assertThat(form.field("price")).isEqualTo("3000");
    assertThat(form.field("quantity")).isEqualTo("10");
    assertThat(form.field("revision")).isEqualTo("1");

    Page saved = browser.post("/staff/bouquets/1", bouquet("夏の花束", "1", "5"));
    assertThat(saved.location()).isEqualTo("/staff/bouquets?saved=1");
    assertThat(browser.get(saved.location()).body()).contains("夏の花束を保存しました。", "販売停止");
  }

  @Test
  void 花束の行の誤りは_画面の行の番号で示し_同じ単品は表の上に出す() {
    shop.item("赤バラ");
    Page page =
        staff(Role.FLORIST)
            .post(
                "/staff/bouquets",
                form(
                    "name 春の花束",
                    "price 1",
                    "saleStatus ON_SALE",
                    "choices 1 赤バラ",
                    "itemId 1",
                    "quantity 1",
                    "itemId ",
                    "quantity ",
                    "itemId 1",
                    "quantity 0"));

    assertThat(page.status()).isEqualTo(422);
    assertThat(page.body())
        .contains("2 か所を直してください。", "赤バラが 2 行あります。1 行にまとめてください。")
        .containsPattern("id=\"line-2-quantity-error\"[^>]*>1 以上の整数を入力してください。")
        .containsPattern(
            "<input(?=[^>]*aria-label=\"3 行目の数量\")(?=[^>]*aria-describedby=\"line-2-quantity-error\")")
        .containsPattern(
            "<select(?=[^>]*aria-label=\"3 行目の単品\")(?=[^>]*aria-describedby=\"composition-error-0\")(?=[^>]*autofocus)");
  }

  @Test
  void 行の変更は_修正の画面でも_JavaScript_なしでできて_更新の回数を引き継ぐ() {
    shop.bouquet("春の花束", 3000);
    HttpBrowser browser = staff(Role.FLORIST);

    Page added =
        browser.post(
            "/staff/bouquets/1/rows",
            Stream.concat(Stream.of(bouquet("夏の花束", "7", "5")), Stream.of("change", "add"))
                .toArray(String[]::new));

    assertThat(added.status()).isEqualTo(200);
    assertThat(added.body()).contains("<h1>花束を直す</h1>", "aria-label=\"2 行目の単品\"");
    assertThat(added.field("revision")).isEqualTo("7");
    assertThat(added.field("name")).isEqualTo("夏の花束");
    assertThat(jdbc.queryForObject("select name from catalog.bouquet", String.class))
        .isEqualTo("春の花束");
  }

  @Test
  void 行には選んだ単品だけを出し_一覧は足す行のひな形に_1_回だけ出す() {
    List.of("C", "A", "B").forEach(shop::item);
    shop.bouquet("春の花束", 3000);
    HttpBrowser browser = staff(Role.FLORIST);

    Page opened = browser.get("/staff/bouquets/1/edit");
    Page refused = browser.post("/staff/bouquets/1", bouquet("夏の花束", "7", "5"));

    assertThat(itemsInRows(opened)).containsExactly("選んでください", "春の花束の花材");
    assertThat(itemsInTemplate(opened)).containsExactly("選んでください", "A", "B", "C", "春の花束の花材");
    assertThat(opened.body()).contains("単品の一覧をすべて出す");
    assertThat(refused.status()).isEqualTo(422);
    assertThat(itemsInRows(refused)).hasSize(2);
  }

  @Test
  void すべて出す操作の後は_入力も一覧も残り_誤りの後も一覧が出続ける() {
    List.of("C", "A", "B").forEach(shop::item);
    shop.bouquet("春の花束", 3000);
    HttpBrowser browser = staff(Role.FLORIST);

    Page shown =
        browser.post(
            "/staff/bouquets/1/rows",
            Stream.concat(Stream.of(bouquet("夏の花束", "1", "5")), Stream.of("change", "show-items"))
                .toArray(String[]::new));

    assertThat(itemsInRows(shown)).containsExactly("選んでください", "A", "B", "C", "春の花束の花材");
    assertThat(shown.body()).doesNotContain("単品の一覧をすべて出す");
    assertThat(shown.field("name")).isEqualTo("夏の花束");
    assertThat(shown.field("allItems")).isEqualTo("true");

    Page refused =
        browser.post(
            "/staff/bouquets/1",
            Stream.concat(Stream.of(bouquet("", "1", "5")), Stream.of("allItems", "true"))
                .toArray(String[]::new));
    assertThat(refused.status()).isEqualTo(422);
    assertThat(refused.field("allItems")).isEqualTo("true");
  }

  @Test
  void 選べる単品は_名前の順に並ぶ() {
    List.of("C", "A", "B").forEach(shop::item);

    assertThat(staff(Role.FLORIST).get("/staff/bouquets/new").body())
        .containsPattern("(?s)>A</option>.*>B</option>.*>C</option>");
  }

  // ---- 先に更新されたとき、故障、知らせ ----

  @Test
  void 先に更新されていたら_入力を残し_最新の内容へのリンクを出す() {
    shop.bouquet("春の花束", 3000);
    jdbc.update("update catalog.item set revision = 2");
    jdbc.update("update catalog.bouquet set revision = 2");
    HttpBrowser browser = staff(Role.values());

    Page item = browser.post("/staff/items/1", item("白バラ", "1"));
    Page bouquet = browser.post("/staff/bouquets/1", bouquet("夏の花束", "1", "5"));

    for (Page page : List.of(item, bouquet)) {
      assertThat(page.status()).isEqualTo(422);
      assertThat(page.body())
          .contains("ほかの人が先に更新しました。入力した内容は、この画面に残っています。")
          .contains("最新の内容を見る", "選ぶと、この画面に入力した内容は消えます。");
      // もう一度送っても断るように、前の回数のままにする
      assertThat(page.field("revision")).isEqualTo("1");
    }
    assertThat(item.body()).contains("href=\"/staff/items/1/edit\"");
    assertThat(item.field("name")).isEqualTo("白バラ");
    assertThat(bouquet.body()).contains("href=\"/staff/bouquets/1/edit\"");
    assertThat(bouquet.field("quantity")).isEqualTo("5");
  }

  @Test
  void 切り替えの故障と_知らない状態では_一覧を読み直さずに_開き直すリンクを出す() {
    shop.bouquet("春の花束", 3000);
    HttpBrowser browser = staff(Role.FLORIST);
    jdbc.execute("alter table catalog.bouquet add constraint broken check (revision < 2)");
    try {
      Page failed = browser.post("/staff/bouquets/1/sale-status", "saleStatus", "STOPPED");
      assertThat(failed.status()).isEqualTo(500);
      assertThat(failed.body())
          .contains("保存できませんでした。もう一度お試しください。", "花束の一覧を開く")
          .doesNotContain("春の花束");
    } finally {
      jdbc.execute("alter table catalog.bouquet drop constraint broken");
    }

    Page unknown = browser.post("/staff/bouquets/1/sale-status", "saleStatus", "SOLD");
    assertThat(unknown.status()).isEqualTo(422);
    assertThat(unknown.body()).contains("販売中か販売停止を選んでください。", "花束の一覧を開く");
  }

  @Test
  void 修正の故障では_入力と更新の回数が残る() {
    shop.bouquet("春の花束", 3000);

    try (var _ = new BrokenInsert(jdbc, "catalog.bouquet_component", "true")) {
      Page page = staff(Role.FLORIST).post("/staff/bouquets/1", bouquet("夏の花束", "1", "5"));

      assertThat(page.status()).isEqualTo(500);
      assertThat(page.body()).contains("保存できませんでした。", "<h1>花束を直す</h1>", "春の花束の花材");
      assertThat(page.field("name")).isEqualTo("夏の花束");
      assertThat(page.field("revision")).isEqualTo("1");
    }
  }

  @ParameterizedTest
  @ValueSource(
      strings = {"saved=999", "saved=x", "himitsu=1", "stopped=", "saved=%3Cscript%3E", "%3Cb=1"})
  void 知らない種類と番号の知らせは出さない(String query) {
    shop.bouquet("春の花束", 3000);
    HttpBrowser browser = staff(Role.values());

    for (String path : List.of("/staff/items?", "/staff/bouquets?")) {
      assertThat(browser.get(path + query).body())
          .contains("春の花束")
          .doesNotContain("を登録しました。", "を保存しました。", "himitsu", "<script>", "class=\"note\"");
    }
  }

  @Test
  void 作り変えた文字は_画面と知らせと誤りで_文字として出る() {
    String name = "<script>alert('x')</script>\"[[${1+1}]]";
    long itemId = shop.item(name);
    shop.bouquet(name, 3000);
    HttpBrowser browser = staff(Role.values());
    String line = "itemId " + itemId;

    List<Page> pages =
        List.of(
            browser.get("/staff/items?saved=1"),
            browser.get("/staff/items/1/edit"),
            browser.post("/staff/items", item(name, "1")),
            browser.get("/staff/bouquets?stopped=1"),
            browser.get("/staff/bouquets/1/edit"),
            browser.post(
                "/staff/bouquets",
                form(
                    "name " + name,
                    "price " + name,
                    "choices 1 " + name,
                    line,
                    "quantity " + name,
                    line,
                    "quantity 1")),
            new HttpBrowser(port).get("/"));

    pages.forEach(page ->
        assertThat(page.body())
            .doesNotContain("<script>alert")
            .contains("&lt;script&gt;alert(", "[[${1+1}]]"));
  }

  // ---- 得意先の画面 ----

  @Test
  void 販売停止の花束の確定では_選び直すことだけを示し_番号を作り変えても内容を出さない() {
    long chosen = shop.bouquet("春の花束", 3000);
    long secret = shop.bouquet("himitsu-hanataba", 7654321);
    HttpBrowser browser = new HttpBrowser(port).withSession(testAccounts.loggedInCustomer());
    String key =
        browser
            .post("/orders/confirm?bouquetId=" + chosen, TestShop.orderEntry(chosen))
            .field("submissionKey");
    jdbc.update("update catalog.bouquet set sale_status = 'STOPPED'");

    Page page =
        browser.post(
            "/orders",
            Stream.concat(
                    Stream.of(TestShop.orderEntry(secret)),
                    Stream.of("submissionKey", key, "shownBouquet", "春の花束　3,000 円（税込み）"))
                .toArray(String[]::new));

    assertThat(page.status()).isEqualTo(422);
    assertThat(page.body())
        .contains("この花束は、販売を停止しました。", "春の花束　3,000 円（税込み）")
        .containsPattern("<a[^>]*href=\"/\"[^>]*>花束を選び直す</a>")
        .doesNotContain("この内容で注文する", "himitsu-hanataba", "7,654,321");
    assertThat(countOf("ordering.customer_order")).isZero();
  }

  @Test
  void 得意先の画面に_店の中だけの情報を出さない() {
    shop.bouquet("春の花束", 3000);
    long stopped = shop.bouquet("himitsu-hanataba", 5000);
    jdbc.update("update catalog.bouquet set sale_status = 'STOPPED' where bouquet_id = ?", stopped);
    jdbc.update("update catalog.item set supplier_name = 'himitsu-shiiresaki'");
    HttpBrowser browser = new HttpBrowser(port).withSession(testAccounts.loggedInCustomer());

    for (Page page :
        List.of(
            browser.get("/"),
            browser.get("/orders/new?bouquetId=1"),
            browser.post("/orders/confirm?bouquetId=1", TestShop.orderEntry(1)),
            browser.get("/orders/new?bouquetId=" + stopped))) {
      assertThat(page.body()).doesNotContain("himitsu", "revision", "購入単位", "リードタイム", "販売停止");
    }
  }

  @ParameterizedTest
  @CsvSource({"1, 1 円", "9999999, '9,999,999 円'"})
  void 価格の境目の値は_どの画面でも同じに出る(int price, String text) {
    shop.bouquet("春の花束", price);
    HttpBrowser customer = new HttpBrowser(port).withSession(testAccounts.loggedInCustomer());

    for (Page page :
        List.of(
            customer.get("/"),
            customer.get("/orders/new?bouquetId=1"),
            customer.post("/orders/confirm?bouquetId=1", TestShop.orderEntry(1)),
            staff(Role.FLORIST).get("/staff/bouquets"))) {
      assertThat(page.body()).containsPattern("(?<![0-9,])" + text);
    }
  }

  @ParameterizedTest
  @EnumSource(
      value = Role.class,
      names = {"PURCHASER", "FLORIST"})
  void 役割ごとに_使える商品の画面だけを開ける(Role role) {
    shop.bouquet("春の花束", 3000);
    HttpBrowser browser = staff(role);
    int forItems = role == Role.PURCHASER ? 200 : 403;
    int forBouquets = role == Role.FLORIST ? 200 : 403;

    for (String path : List.of("/staff/items", "/staff/items/new", "/staff/items/1/edit")) {
      assertThat(browser.get(path).status()).as(path).isEqualTo(forItems);
    }
    for (String path :
        List.of("/staff/bouquets", "/staff/bouquets/new", "/staff/bouquets/1/edit")) {
      assertThat(browser.get(path).status()).as(path).isEqualTo(forBouquets);
    }
  }

  private HttpBrowser staff(Role... roles) {
    return new HttpBrowser(port).withSession(testAccounts.loggedInStaff(roles));
  }

  private List<String> rows() {
    return jdbc.queryForList(
        "select t::text from catalog.bouquet t union all select t::text from catalog.item t",
        String.class);
  }

  private static String[] item(String name, String revision) {
    return new String[] {
      "name", name,
      "shelfLifeDays", "5",
      "purchaseUnit", "10",
      "leadTimeDays", "0",
      "supplierName", "B 園芸",
      "revision", revision
    };
  }

  private static String[] bouquet(String name, String revision, String quantity) {
    return new String[] {
      "name", name,
      "price", "4000",
      "saleStatus", "STOPPED",
      "itemId", "1",
      "quantity", quantity,
      "choices", "1 春の花束の花材",
      "revision", revision
    };
  }

  /** 「名前 値」の並びを、送る形にします。 */
  private static String[] form(String... fields) {
    return Stream.of(fields)
        .flatMap(field -> Stream.of(field.split(" ", 2)))
        .toArray(String[]::new);
  }

  private static List<String> itemsInRows(Page page) {
    return itemsIn(page.body().replaceAll("(?s)<template.*?</template>", ""));
  }

  private static List<String> itemsInTemplate(Page page) {
    return itemsIn(page.body().replaceAll("(?s)^.*<template data-row-template", "<template"));
  }

  /** 単品を選ぶ欄の項目を、上から並べます。 */
  private static List<String> itemsIn(String body) {
    return Pattern.compile("(?s)<select\\s[^>]*name=\"itemId\".*?</select>")
        .matcher(body)
        .results()
        .flatMap(select ->
            Pattern.compile("<option[^>]*>([^<]*)</option>").matcher(select.group()).results())
        .map(option -> option.group(1))
        .toList();
  }
}
