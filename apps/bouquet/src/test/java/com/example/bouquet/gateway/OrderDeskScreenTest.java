package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.OrderCheckResult;
import com.example.bouquet.ordering.application.OrderInput;
import com.example.bouquet.ordering.application.PlacementResult;
import java.net.URI;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.springframework.web.util.HtmlUtils;

/**
 * S2 受注一覧の、範囲、絞り込み、50 件ずつ、受注 1 件の内容（W34 から W37）。
 *
 * <p>保存先はほかの試験と同じなので、日付は試験ごとに、ほかの試験が使わない遠い日にする。
 */
@Tag("u5")
@DisplayName("S2 受注一覧の範囲、絞り込み、内容")
class OrderDeskScreenTest extends EntryTestApp {

  private static final String ORDERS = "/staff/orders";

  /** 過去の範囲で絞り込むアドレスの始まり。今日以降の受注を増やすと、U1 の一覧の試験（全件が 1 ページに収まる前提）を崩すので、 多くの受注を使う試験は過去の範囲で確かめる。 */
  private static final String PAST = ORDERS + "?scope=past&";

  private static final ZoneOffset JAPAN = ZoneOffset.ofHours(9);
  private static final DateTimeFormatter DATE =
      DateTimeFormatter.ofPattern("M/d（E）", Locale.JAPANESE);
  private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("M/d HH:mm");
  private static final Pattern ROW =
      Pattern.compile("(?s)data-testid=\"order-row\"[^>]*>(.*?)</tr>");
  private static final Pattern ADDRESS =
      Pattern.compile("(?:href|data-part-address)=\"(/staff/orders[^\"]*)\"");
  private static final Set<String> ADDRESS_NAMES =
      Set.of("scope", "deliveryDate", "shippingDate", "page", "order");
  private static final String NOT_LOADED = "受注を読み込めませんでした。もう一度お試しください";
  private static final String DETAIL_NOT_LOADED = "受注の内容を読み込めませんでした。もう一度お試しください";

  private EntryClient client;
  private String bouquetId;

  @BeforeEach
  void logIn(TestInfo test) {
    String name = "desk-" + test.getTestMethod().orElseThrow().getName();
    client = newClient();
    client.login(name, registerStaff(name));
    bouquetId = registerBouquet(name + "の花束", "3");
  }

  @Test
  @DisplayName("範囲の切り替えは、今日以降と過去の 2 つのラジオボタンで、開いたときは今日以降を選んでいる（BR29.1、RD44）")
  void showsScopeChoice() {
    String page = client.get(ORDERS).body();

    assertThat(page)
        .contains("data-testid=\"order-scope\"", "<legend>表示する範囲</legend>")
        .containsPattern("<input type=\"radio\" name=\"scope\" value=\"upcoming\"[^>]*checked")
        .containsPattern(
            "<input type=\"radio\" name=\"scope\" value=\"past\"(?![^>]*checked)[^>]*>");
    assertThat(client.get(ORDERS + "?scope=past").body())
        .containsPattern("<input type=\"radio\" name=\"scope\" value=\"past\"[^>]*checked");
  }

  @Test
  @DisplayName("出荷日と届け日で絞り込み、件数は「条件に合う受注：N 件」になる（AC3.2.1 から AC3.2.3、BR29.3）")
  void filtersByDates() {
    LocalDate first = LocalDate.parse("2003-01-21");
    LocalDate second = first.plusDays(1);
    String a = place(first, "10:00");
    String b = place(first, "11:00");
    String c = place(second, "10:00");

    assertThat(numbers(PAST + "shippingDate=" + first)).containsExactly(a, b);
    assertThat(statusOf(PAST + "shippingDate=" + first)).isEqualTo("条件に合う受注：2 件");
    assertThat(numbers(PAST + "deliveryDate=" + second.plusDays(1))).containsExactly(c);
    assertThat(numbers(PAST + "shippingDate=" + first + "&deliveryDate=" + second))
        .containsExactly(a, b);
    String neither = PAST + "shippingDate=" + first + "&deliveryDate=" + second.plusDays(1);
    assertThat(numbers(neither)).isEmpty();
    assertThat(statusOf(neither)).isEqualTo("条件に合う受注：0 件");
    assertThat(client.get(neither).body())
        .contains("条件に合う受注はありません", "data-testid=\"filter-clear\"");
  }

  @Test
  @DisplayName("届け日の前日が範囲に入らなければ、届け日は「すべて」として扱う（BR29.3、Q13）")
  void ignoresDeliveryDateOutsideScope() {
    LocalDate today = LocalDate.now(JAPAN);

    String page = client.get(ORDERS + "?deliveryDate=" + today).body();

    assertThat(page).containsPattern("今日以降に出荷する受注：[0-9]+ 件");
    assertThat(selected(page, "deliveryDate")).isEmpty();
  }

  @Test
  @DisplayName("ほかの範囲の日は「すべて」として扱い、絞り込みのない件数の文にする（BR29.3、BR30.1）")
  void ignoresDateOfOtherScope() {
    LocalDate upcoming = LocalDate.parse("2900-02-21");
    place(upcoming, "10:00");

    String page = client.get(ORDERS + "?scope=past&shippingDate=" + upcoming).body();

    assertThat(page).containsPattern("過去に出荷した受注：[0-9]+ 件");
    assertThat(selected(page, "shippingDate")).isEmpty();
  }

  @Test
  @DisplayName("選べる日は、その範囲に受注がある日だけで、先頭は「すべて」。並びは一覧と同じ向き（BR29.4）")
  void listsSelectableDates() {
    LocalDate first = LocalDate.parse("2900-03-21");
    LocalDate past = LocalDate.parse("2001-03-21");
    place(first, "10:00");
    place(first.plusDays(1), "10:00");
    place(past, "10:00");
    place(past.plusDays(1), "10:00");

    String upcoming = client.get(ORDERS).body();
    assertThat(firstOption(upcoming, "shippingDate")).isEqualTo("すべて");
    assertThat(firstOption(upcoming, "deliveryDate")).isEqualTo("すべて");
    assertThat(optionValues(upcoming, "shippingDate"))
        .containsSubsequence(first.toString(), first.plusDays(1).toString())
        .doesNotContain(first.plusDays(2).toString(), past.toString());
    assertThat(optionValues(upcoming, "deliveryDate"))
        .containsSubsequence(first.plusDays(1).toString(), first.plusDays(2).toString());
    assertThat(upcoming).contains(">" + DATE.format(first) + "</option>");

    String older = client.get(ORDERS + "?scope=past").body();
    assertThat(optionValues(older, "shippingDate"))
        .containsSubsequence(past.plusDays(1).toString(), past.toString())
        .doesNotContain(first.toString());
  }

  @Test
  @DisplayName("選んだ日に受注がなければ、その日を並びの決まった位置に足して、選んだ状態で示す（BR29.4）")
  void keepsAppliedDateInList() {
    LocalDate first = LocalDate.parse("2003-04-21");
    LocalDate empty = first.plusDays(4);
    place(first, "10:00");
    place(first.plusDays(8), "10:00");

    String page = client.get(PAST + "shippingDate=" + empty).body();

    assertThat(selected(page, "shippingDate")).isEqualTo(empty.toString());
    assertThat(optionValues(page, "shippingDate"))
        .containsSubsequence(first.plusDays(8).toString(), empty.toString(), first.toString());
    assertThat(page).contains("条件に合う受注はありません");
  }

  @Test
  @DisplayName("51 件以上は 50 件ずつに分け、範囲の文とページの移動を示す。最後より大きいページは最後のページにする（BR29.5、NFR2.16）")
  void dividesIntoPages() {
    LocalDate day = LocalDate.parse("2003-05-21");
    List<String> placed = IntStream.range(0, 101).mapToObj(i -> place(day, "10:00")).toList();
    String filter = PAST + "shippingDate=" + day;

    String first = client.get(filter).body();
    assertThat(EntryClient.texts(ROW, first)).hasSize(50);
    assertThat(numbersIn(first)).isEqualTo(placed.subList(0, 50));
    assertThat(textOf(first, "order-page-range")).contains("1 から 50 件 / 全 101 件");
    assertThat(statusIn(first)).isEqualTo("条件に合う受注：101 件。1 から 50 件を示しています");
    assertThat(pageLinks(first)).containsExactly("次の 50 件");

    String second = client.get(filter + "&page=2").body();
    assertThat(numbersIn(second)).isEqualTo(placed.subList(50, 100));
    assertThat(textOf(second, "order-page-range")).contains("51 から 100 件 / 全 101 件");
    assertThat(pageLinks(second)).containsExactly("前の 50 件", "次の 50 件");
    assertThat(addresses(second))
        .contains(PAST + "shippingDate=" + day + "&page=3", PAST + "shippingDate=" + day);

    String last = client.get(filter + "&page=9").body();
    assertThat(numbersIn(last)).isEqualTo(placed.subList(100, 101));
    assertThat(textOf(last, "order-page-range")).contains("101 から 101 件 / 全 101 件");
    assertThat(pageLinks(last)).containsExactly("前の 50 件");
  }

  @Test
  @DisplayName("50 件以下なら、ページの移動を出さない（BR29.5）")
  void hidesPagesUpToFifty() {
    LocalDate day = LocalDate.parse("2003-06-21");
    IntStream.range(0, 50).forEach(i -> place(day, "10:00"));

    String page = client.get(PAST + "shippingDate=" + day).body();

    assertThat(EntryClient.texts(ROW, page)).hasSize(50);
    assertThat(page).doesNotContain("data-testid=\"order-pages\"");
    assertThat(statusIn(page)).isEqualTo("条件に合う受注：50 件");
  }

  @Test
  @DisplayName("今日以降に受注がなければ「今日以降の受注はありません」。範囲の切り替え、選択欄、0 件の文は示したまま（BR29.6、BR29.5）")
  void showsNoUpcomingOrders() {
    String page = at(OffsetDateTime.parse("2998-12-01T10:00:00+09:00"), this::openFresh);

    assertThat(page)
        .contains("今日以降の受注はありません", "data-testid=\"order-scope\"", "name=\"shippingDate\"")
        .contains("name=\"deliveryDate\"")
        .doesNotContain("data-testid=\"filter-clear\"", "data-testid=\"order-row\"");
    assertThat(statusIn(page)).isEqualTo("今日以降に出荷する受注：0 件");
  }

  @Test
  @DisplayName("過去に受注がなければ「過去の受注はありません」（BR29.6）")
  void showsNoPastOrders() {
    String page =
        at(OffsetDateTime.parse("2000-01-05T10:00:00+09:00"), () -> openFresh("?scope=past"));

    assertThat(page).contains("過去の受注はありません", "data-testid=\"order-scope\"");
    assertThat(statusIn(page)).isEqualTo("過去に出荷した受注：0 件");
  }

  @Test
  @DisplayName("「絞り込みを解く」は、同じ範囲の絞り込みのない一覧に戻し、操作の場所を届け日の選択欄に移す（BR29.6、BR30.1）")
  void clearsFilter() {
    String page = client.get(ORDERS + "?scope=past&shippingDate=2001-07-21").body();

    assertThat(page)
        .containsPattern(
            "<a href=\"/staff/orders\\?scope=past\"[^>]*data-focus-after=\"delivery-date\""
                + "[^>]*data-testid=\"filter-clear\"");
  }

  @Test
  @DisplayName("過去は出荷日の新しい順、同じ出荷日は受注日時の早い順に並べる（BR29.2）")
  void ordersPastNewestFirst() {
    LocalDate day = LocalDate.parse("2001-08-21");
    String later = place(day, "12:00");
    String earlier = place(day, "09:00");
    String older = place(day.minusDays(1), "10:00");
    String filter = ORDERS + "?scope=past&shippingDate=";

    assertThat(numbers(filter + day)).containsExactly(earlier, later);
    assertThat(numbers(filter + day.minusDays(1))).containsExactly(older);
    assertThat(statusOf(filter + day)).isEqualTo("条件に合う受注：2 件");
  }

  @Test
  @DisplayName("表の最後に「目印」の列を置き、U5 でできる受注は空の欄にする（BR31.5）")
  void showsEmptyMarkColumn() {
    LocalDate day = LocalDate.parse("2003-09-21");
    place(day, "10:00");

    String page = client.get(PAST + "shippingDate=" + day).body();

    assertThat(page)
        .contains("<th scope=\"col\">目印</th>")
        .containsPattern("<td data-testid=\"order-mark\"></td>");
  }

  @Test
  @DisplayName("リンクと示しているアドレスには、scope、deliveryDate、shippingDate、page、order だけを入れる（BR30.2、SD33）")
  void keepsOnlyChoicesInAddresses() {
    LocalDate day = LocalDate.parse("2003-10-21");
    String number = placeWith(day, "目印 次郎", "目印県見本市 9-9", "000-0000-0098", "", "");
    IntStream.range(0, 60).forEach(i -> place(day, "10:00"));

    String page = client.get(PAST + "shippingDate=" + day + "&page=2&order=" + number).body();

    assertThat(addresses(page)).isNotEmpty();
    for (String address : addresses(page)) {
      assertThat(namesIn(address)).as(address).isSubsetOf(ADDRESS_NAMES);
      assertThat(address).doesNotContain("目印", "000-0000-0098");
    }
  }

  @Test
  @DisplayName("答えには控えに残させない設定が付き、ログインしていなければ、値が付いていてもログインの画面に移す（NFR8.12、BR32.2）")
  void keepsAnswersPrivate() {
    HttpResponse<String> response = client.get(ORDERS + "?scope=past&page=2");
    HttpResponse<String> stranger = newClient().get(ORDERS + "?scope=past&order=A-0001");

    assertThat(response.headers().firstValue("Cache-Control")).hasValue("no-store");
    assertThat(stranger.statusCode()).isEqualTo(303);
    assertThat(location(stranger)).startsWith("/staff/login");
    assertThat(stranger.body()).doesNotContain("A-0001");
  }

  @Test
  @DisplayName("一覧を読めなければ、500 で見出し、文、番号だけを示し、範囲の切り替えも選択欄も、内容も示さない（BR32.1、OD12）")
  void showsOnlyFailureWhenListBreaks() {
    LocalDate day = LocalDate.parse("2003-11-21");
    String number = place(day, "10:00");
    long before = lines("op=listOrders kind=fault");
    long detailFaults = lines("op=getOrder");

    HttpResponse<String> response =
        whileOrderListBreaks(() -> client.get(PAST + "shippingDate=" + day + "&order=" + number));

    assertThat(response.statusCode()).isEqualTo(500);
    assertThat(response.body())
        .contains("<h1>受注一覧</h1>", NOT_LOADED, "data-testid=\"orders-failed\"")
        .containsPattern("問い合わせの番号：[0-9a-z]{8}")
        .doesNotContain(
            "data-part=\"orders\"",
            "name=\"scope\"",
            "<select",
            "0 件",
            "受注はありません",
            "data-testid=\"order-detail\"");
    assertThat(lines("op=listOrders kind=fault")).isEqualTo(before + 1);
    assertThat(lines("op=getOrder")).isEqualTo(detailFaults);
  }

  @Test
  @DisplayName("一覧と内容を開く、見つからない、読めない値では、記録の行が増えない（OD13、BR32.2）")
  void writesNothingWhenReading() {
    LocalDate day = LocalDate.parse("2003-12-21");
    String number = place(day, "10:00");
    long before = log().lines().count();

    client.get(PAST + "shippingDate=" + day);
    client.get(PAST + "shippingDate=" + day + "&order=" + number);
    client.get(ORDERS + "?order=A-99999999");
    client.get(ORDERS + "?order=" + "%3Cscript%3E" + "&page=abc&deliveryDate=2026-02-30");
    client.get(ORDERS + "?scope=past&page=2");

    assertThat(log().lines().count()).isEqualTo(before);
  }

  @Test
  @DisplayName("目印の値（名前、住所、電話番号、メールアドレス、メッセージ）と、受注番号と絞り込みの値は、故障の記録にも出ない（NFR8.10、NFR8.11、OD12）")
  void keepsPersonalValuesOutOfLog() {
    LocalDate day = LocalDate.parse("2004-01-21");
    String number =
        placeWith(day, "目印 三郎", "目印県見本市 3-3", "000-0000-0097", "目印のメッセージ", "mejirushi@example.com");
    String detail = PAST + "shippingDate=" + day + "&order=" + number;
    // 確定の記録には受注番号が入る（U4）。読んだあとに足された行だけを調べる
    int before = log().length();

    client.get(detail);
    whileOrderListBreaks(() -> client.get(detail));
    whileOrderReadingBreaks(() -> client.get(detail));
    whileMaterialListBreaks(() -> client.get(detail));

    String added = log().substring(before);
    assertThat(added).contains("op=listOrders kind=fault", "op=getOrder kind=fault");
    assertThat(added)
        .doesNotContain(
            "目印 三郎",
            "目印県",
            "000-0000-0097",
            "目印のメッセージ",
            "mejirushi@example.com",
            number,
            day.toString());
  }

  @Test
  @DisplayName("受注番号を押すと、一覧の下に W37 の項目を示し、選んだ行に印を付ける（BR31.1、BR31.3、AC3.3.1）")
  void showsDetail() {
    LocalDate day = LocalDate.parse("2004-02-21");
    OffsetDateTime orderedAt = day.minusDays(10).atTime(LocalTime.parse("10:15")).atOffset(JAPAN);
    String number =
        placeWith(
            day,
            orderedAt,
            "目印 四郎",
            "目印県見本市\n4-4",
            "000-0000-0096",
            "お誕生日\nおめでとう",
            "yon@example.com");
    String other = place(day, "11:00");

    HttpResponse<String> response = client.get(PAST + "shippingDate=" + day + "&order=" + number);

    assertThat(response.statusCode()).isEqualTo(200);
    String page = response.body();
    assertThat(page)
        .contains("data-testid=\"order-detail\"")
        .containsPattern(
            "<h2 id=\"order-detail-heading\" tabindex=\"-1\"[^>]*>受注 " + number + " の内容</h2>");
    assertThat(textOf(page, "order-detail"))
        .contains(
            "desk-showsDetailの花束",
            TIME.format(orderedAt),
            DATE.format(day.plusDays(1)),
            DATE.format(day),
            "目印 四郎",
            "目印県見本市 4-4",
            "000-0000-0096",
            "お誕生日 おめでとう",
            "見本 花子",
            "000-0000-0001",
            "yon@example.com",
            "5,500 円",
            "desk-showsDetailの花束の花材 3 本");
    assertThat(page)
        .contains("目印県見本市\n4-4", "お誕生日\nおめでとう")
        .containsPattern("<a href=\"[^\"]*order=" + number + "\"[^>]*aria-current=\"true\"")
        .doesNotContainPattern("<a href=\"[^\"]*order=" + other + "\"[^>]*aria-current");
  }

  @Test
  @DisplayName("選んだ受注が今のページになくても、内容を示す（BR31.1）")
  void showsDetailOutsidePage() {
    String number = place(LocalDate.parse("2004-03-21"), "10:00");
    place(LocalDate.parse("2004-03-25"), "10:00");

    String page = client.get(PAST + "shippingDate=2004-03-25&order=" + number).body();

    assertThat(page).contains("受注 " + number + " の内容");
    assertThat(numbersIn(page)).doesNotContain(number);
  }

  @Test
  @DisplayName("メッセージとメールアドレスが空なら「なし」と示し、書式の記号は文字として示す（BR31.2、AC3.3.3、SD32）")
  void showsEmptyAndMarkupAsText() {
    LocalDate day = LocalDate.parse("2004-04-21");
    String empty = placeWith(day, "空の欄 五郎", "見本県", "000-0000-0095", "", "");
    String markup =
        placeWith(day, "<b>太字</b>", "<script>alert(1)</script>", "000-0000-0094", "<i>斜め</i>", "");

    String emptyPage = client.get(ORDERS + "?order=" + empty).body();
    assertThat(detailItems(emptyPage)).containsSubsequence("お届けメッセージ なし", "メールアドレス なし");

    String markupPage = client.get(ORDERS + "?order=" + markup).body();
    assertThat(markupPage)
        .contains("&lt;b&gt;太字&lt;/b&gt;", "&lt;script&gt;alert(1)&lt;/script&gt;")
        .contains("&lt;i&gt;斜め&lt;/i&gt;")
        .doesNotContain("<b>太字</b>", "<script>alert(1)</script>", "<i>斜め</i>");
  }

  @Test
  @DisplayName("見つからない受注は、404 で一覧を示したまま「この受注は見つかりません」を示す（BR31.4、SD30）")
  void showsNotFound() {
    for (String number : List.of("A-99999999", "A-012", "a-0012", "x")) {
      HttpResponse<String> response = client.get(ORDERS + "?order=" + number);

      assertThat(response.statusCode()).as(number).isEqualTo(404);
      assertThat(response.body())
          .contains("data-part=\"orders\"", "この受注は見つかりません", "data-testid=\"order-not-found\"")
          .containsPattern("id=\"order-detail-heading\" tabindex=\"-1\"");
    }
  }

  @Test
  @DisplayName("内容を読めなければ、500 で一覧を示したまま、文と番号を示し、op=getOrder の故障を 1 行残す（BR32.1、OD12）")
  void showsDetailFailure() {
    LocalDate day = LocalDate.parse("2004-05-21");
    String number = place(day, "10:00");
    String detail = PAST + "shippingDate=" + day + "&order=" + number;

    for (Breaker breaker :
        List.<Breaker>of(this::whileOrderReadingBreaks, this::whileMaterialListBreaks)) {
      long before = lines("op=getOrder kind=fault");

      HttpResponse<String> response = breaker.during(() -> client.get(detail));

      assertThat(response.statusCode()).isEqualTo(500);
      assertThat(response.body())
          .contains(
              "data-part=\"orders\"", DETAIL_NOT_LOADED, "data-testid=\"order-detail-failed\"")
          .containsPattern("問い合わせの番号：[0-9a-z]{8}")
          .doesNotContain("受注 " + number + " の内容");
      assertThat(numbersIn(response.body())).containsExactly(number);
      assertThat(lines("op=getOrder kind=fault")).isEqualTo(before + 1);
    }
  }

  @Test
  @DisplayName("範囲、絞り込み、ページを変えるリンクとフォームは、選んだ受注番号を持たない（BR30.1）")
  void closesDetailWhenChoiceChanges() {
    LocalDate day = LocalDate.parse("2004-06-21");
    List<String> placed = IntStream.range(0, 60).mapToObj(i -> place(day, "10:00")).toList();

    String page = client.get(PAST + "shippingDate=" + day + "&order=" + placed.getFirst()).body();

    assertThat(page).doesNotContain("name=\"order\"");
    assertThat(linksIn(page, "order-pages"))
        .isNotEmpty()
        .allMatch(link -> !link.contains("order="));
  }

  /** 故障を起こしている間に、操作を動かす部品。 */
  private interface Breaker {
    HttpResponse<String> during(java.util.function.Supplier<HttpResponse<String>> operation);
  }

  private String openFresh() {
    return openFresh("");
  }

  /** 決まった時刻の間にログインし直してから開く。 */
  private String openFresh(String query) {
    String name = "desk-at-" + UUID.randomUUID();
    EntryClient fresh = newClient();
    fresh.login(name, registerStaff(name));
    return fresh.get(ORDERS + query).body();
  }

  /** 決めた日に出荷する受注を、その 10 日前の決めた時刻に受けたことにして確定する。 */
  private String place(LocalDate shippingDate, String time) {
    return placeOrder(
        bouquetId,
        shippingDate,
        shippingDate.minusDays(10).atTime(LocalTime.parse(time)).atOffset(JAPAN));
  }

  private String placeWith(
      LocalDate shippingDate,
      String recipient,
      String address,
      String phone,
      String message,
      String email) {
    return placeWith(
        shippingDate,
        shippingDate.minusDays(10).atTime(LocalTime.NOON).atOffset(JAPAN),
        recipient,
        address,
        phone,
        message,
        email);
  }

  private String placeWith(
      LocalDate shippingDate,
      OffsetDateTime orderedAt,
      String recipient,
      String address,
      String phone,
      String message,
      String email) {
    OrderInput input =
        new OrderInput(
            bouquetId,
            shippingDate.plusDays(1).toString(),
            new OrderInput.RecipientInput(recipient, address, phone),
            message,
            new OrderInput.CustomerInput("見本 花子", "000-0000-0001", email));
    OrderCheckResult checked = ordering.checkOrder(input, orderedAt);
    assertThat(checked).isInstanceOf(OrderCheckResult.Ok.class);
    PlacementResult placed =
        ordering.placeOrder(
            input,
            ((OrderCheckResult.Ok) checked).quote(),
            UUID.randomUUID().toString(),
            OrderChannel.WEB,
            orderedAt);
    assertThat(placed).isInstanceOf(PlacementResult.Placed.class);
    return ((PlacementResult.Placed) placed).orderNumber();
  }

  private List<String> numbers(String address) {
    return numbersIn(client.get(address).body());
  }

  private static List<String> numbersIn(String page) {
    return EntryClient.texts(ROW, page).stream().map(row -> row.split(" ")[0]).toList();
  }

  private String statusOf(String address) {
    return statusIn(client.get(address).body());
  }

  private static String statusIn(String page) {
    return textOf(page, "order-count");
  }

  /** 試験の印の付いた要素の中の文字。印の付いた要素の終わりまでを、同じ名前の閉じる印で探す。 */
  private static String textOf(String page, String testId) {
    Matcher start =
        Pattern.compile("<([a-z0-9]+)[^>]*data-testid=\"" + testId + "\"[^>]*>").matcher(page);
    assertThat(start.find()).as(testId).isTrue();
    String tag = start.group(1);
    int depth = 1;
    Matcher tags = Pattern.compile("<(/?)" + tag + "\\b[^>]*>").matcher(page);
    tags.region(start.end(), page.length());
    while (tags.find()) {
      depth += tags.group(1).isEmpty() ? 1 : -1;
      if (depth == 0) {
        String inside = page.substring(start.end(), tags.start()).replaceAll("<[^>]+>", " ");
        return HtmlUtils.htmlUnescape(inside).replaceAll("\\s+", " ").strip();
      }
    }
    throw new AssertionError("閉じていない要素: " + testId);
  }

  /** 内容の項目を、「見出し 値」の文字で並べる。 */
  private static List<String> detailItems(String page) {
    return Pattern.compile("(?s)<dt>(.*?)</dt>\\s*<dd[^>]*>(.*?)</dd>")
        .matcher(page)
        .results()
        .map(item -> HtmlUtils.htmlUnescape(item.group(1) + " " + item.group(2)))
        .map(text -> text.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").strip())
        .toList();
  }

  /** 表の上のページの移動にあるリンクの文。表の下にも同じものがある。 */
  private static List<String> pageLinks(String page) {
    Matcher nav =
        Pattern.compile("(?s)<nav [^>]*data-testid=\"order-pages\"[^>]*>(.*?)</nav>").matcher(page);
    assertThat(nav.find()).isTrue();
    assertThat(page.split("data-testid=\"order-pages\"", -1)).hasSize(3);
    return Pattern.compile("(?s)<a [^>]*data-testid=\"order-page-link\"[^>]*>(.*?)</a>")
        .matcher(nav.group(1))
        .results()
        .map(link -> link.group(1).strip())
        .toList();
  }

  private static List<String> linksIn(String page, String testId) {
    Matcher part =
        Pattern.compile("(?s)<nav [^>]*data-testid=\"" + testId + "\"[^>]*>(.*?)</nav>")
            .matcher(page);
    return part.results()
        .flatMap(found -> Pattern.compile("href=\"([^\"]*)\"").matcher(found.group(1)).results())
        .map(found -> HtmlUtils.htmlUnescape(found.group(1)))
        .toList();
  }

  private static List<String> addresses(String page) {
    return ADDRESS
        .matcher(page)
        .results()
        .map(found -> HtmlUtils.htmlUnescape(found.group(1)))
        .toList();
  }

  private static List<String> namesIn(String address) {
    String query = URI.create(address).getRawQuery();
    return query == null
        ? List.of()
        : Arrays.stream(query.split("&")).map(pair -> pair.split("=")[0]).toList();
  }

  private static String selectOf(String page, String name) {
    Matcher select =
        Pattern.compile("(?s)<select [^>]*name=\"" + name + "\"[^>]*>(.*?)</select>").matcher(page);
    assertThat(select.find()).as(name).isTrue();
    return select.group(1);
  }

  private static List<String> optionValues(String page, String name) {
    return Pattern.compile("<option value=\"([^\"]*)\"")
        .matcher(selectOf(page, name))
        .results()
        .map(found -> found.group(1))
        .toList();
  }

  private static String firstOption(String page, String name) {
    Matcher option =
        Pattern.compile("<option value=\"\"[^>]*>([^<]*)</option>").matcher(selectOf(page, name));
    assertThat(option.find()).isTrue();
    return option.group(1);
  }

  private static String selected(String page, String name) {
    Matcher option =
        Pattern.compile("<option value=\"([^\"]*)\"[^>]*selected").matcher(selectOf(page, name));
    return option.find() ? option.group(1) : "";
  }

  private static long lines(String text) {
    return log().lines().filter(line -> line.contains(text)).count();
  }
}
