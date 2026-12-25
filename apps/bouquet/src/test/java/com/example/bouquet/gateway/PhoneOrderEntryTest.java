package com.example.bouquet.gateway;

import static com.example.bouquet.gateway.EntryClient.hiddenFields;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.productcatalog.application.ListedBouquetView;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.web.util.HtmlUtils;

/** S7 電話の注文の入力の画面を開く（W46、BR38.2、BR38.4、BR39.2、BR39.6 から BR39.8、BR41.1 から BR41.3）。 */
@Tag("u8")
@DisplayName("S7 を開く")
class PhoneOrderEntryTest extends EntryTestApp {

  private static final String NEW = "/staff/phone-orders/new";
  private static final String UNKNOWN_HINT = "受け付けたかどうか分からないときは、新しく入力する前に、受注一覧で受注番号を確かめてください";
  private static final Pattern DATE_OPTION =
      Pattern.compile("<option value=\"(\\d{4}-\\d\\d-\\d\\d)\"");
  private static final Pattern BOUQUET_OPTION =
      Pattern.compile("<option value=\"([0-9a-f-]{36})\"[^>]*>([^<]*)</option>");
  private static final Pattern INQUIRY = Pattern.compile("問い合わせの番号：([0-9a-z]{8})");
  private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("M/d");

  private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Tokyo"));
  private EntryClient client;

  @BeforeEach
  void logIn() {
    client = newClient();
    String name = "phone-entry-" + UUID.randomUUID().toString().substring(0, 8);
    client.login(name, registerStaff(name));
  }

  @Test
  @DisplayName("見出し、案内の文、欄の順、支払いの案内を示し、カードの欄を置かない。答えは控えに残させない（W46、BR39.8、BR41.3）")
  void showsEntryScreen() {
    registerBouquet("電話で選ぶ花束", "5");

    HttpResponse<String> response = client.get(NEW);
    String page = response.body();

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
    assertThat(page)
        .contains("電話の注文を入力する", "お支払い方法は、電話でご案内ください")
        .doesNotContain("カード", "cc-number", "お支払い方法は店からご案内します。");
    assertThat(
            List.of(
                    UNKNOWN_HINT,
                    "id=\"bouquetId\"",
                    "id=\"deliveryDate\"",
                    "id=\"recipientName\"",
                    "id=\"recipientAddress\"",
                    "id=\"recipientPhone\"",
                    "id=\"message\"",
                    "お支払い方法は、電話でご案内ください",
                    "id=\"customerName\"",
                    "id=\"customerPhone\"",
                    "id=\"customerEmail\"")
                .stream()
                .map(page::indexOf)
                .toList())
        .doesNotContain(-1)
        .isSorted();
  }

  @Test
  @DisplayName("花束は「出す」の花束だけを C1 と同じ並びで「名前（税込 価格）」の形で並べ、最初は「選んでください」（BR38.2）")
  void listsOnlyListedBouquets() {
    registerBouquet("電話で出す花束", "5");
    String hidden = registerBouquet("電話で隠す花束", "5");
    database
        .sql("UPDATE bouquet SET listed = FALSE WHERE bouquet_id = :id")
        .param("id", hidden)
        .update();

    String page = client.get(NEW).body();

    List<String> expected =
        catalog.listListedBouquets().stream()
            .map(bouquet -> String.format("%s（税込 %,d 円）", bouquet.name(), bouquet.price()))
            .toList();
    assertThat(
            BOUQUET_OPTION
                .matcher(page)
                .results()
                .map(option -> HtmlUtils.htmlUnescape(option.group(2)))
                .toList())
        .isEqualTo(expected)
        .contains("電話で出す花束（税込 5,500 円）")
        .noneMatch(text -> text.contains("電話で隠す花束"));
    assertThat(page).containsPattern("<option value=\"\" selected[^>]*>選んでください</option>");
  }

  @Test
  @DisplayName("届け日は範囲の中の日だけを並べ、範囲を文で示す（BR38.4）")
  void listsDeliveryDatesInRange() {
    registerBouquet("電話で届け日を見る花束", "5");

    String page = client.get(NEW).body();

    assertThat(allMatches(DATE_OPTION, page))
        .hasSize(28)
        .startsWith(today.plusDays(3).toString())
        .endsWith(today.plusDays(30).toString());
    assertThat(page)
        .contains(
            SHORT.format(today.plusDays(3)) + " から " + SHORT.format(today.plusDays(30)) + " までの日");
  }

  @Test
  @DisplayName("送り直しを見分ける印は 16 進の小文字 32 桁で、開くたびに違う（BR39.2）")
  void createsNewKeyEachTime() {
    registerBouquet("電話で印を見る花束", "5");

    String key = hiddenFields(client.get(NEW).body()).get("submissionKey");

    assertThat(key).matches("[0-9a-f]{32}");
    assertThat(hiddenFields(client.get(NEW).body()).get("submissionKey")).isNotEqualTo(key);
  }

  @Test
  @DisplayName("「出す」の花束が 1 つもないときは、欄を示さず、次にすることと S6 へのリンクを示す（BR39.7）")
  void explainsWhenNoBouquetIsListed() {
    List<String> listed =
        catalog.listListedBouquets().stream().map(ListedBouquetView::bouquetId).toList();
    database.sql("UPDATE bouquet SET listed = FALSE").update();
    HttpResponse<String> response;
    try {
      response = client.get(NEW);
    } finally {
      listed.forEach(id ->
          database
              .sql("UPDATE bouquet SET listed = TRUE WHERE bouquet_id = :id")
              .param("id", id)
              .update());
    }

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body())
        .contains("いま注文できる花束はありません", "花束を出すには、花束の画面で「出す」にしてください", "href=\"/staff/bouquets\"")
        .doesNotContain("id=\"recipientName\"", "花束を読み込めませんでした");
  }

  @Test
  @DisplayName("花束を読めないときは、文と問い合わせの番号を示し、記録の行と番号が同じ。0 件の文は出さない（BR39.6）")
  void explainsUnreadableBouquets() {
    HttpResponse<String> response = whileBouquetListBreaks(() -> client.get(NEW));

    assertThat(response.statusCode()).isEqualTo(500);
    assertThat(response.body())
        .contains("花束を読み込めませんでした。もう一度お試しください")
        .doesNotContain("いま注文できる花束はありません", "id=\"recipientName\"");
    Matcher inquiry = INQUIRY.matcher(response.body());
    assertThat(inquiry.find()).as("問い合わせの番号がある").isTrue();
    assertThat(log().lines().filter(line -> line.contains("id=" + inquiry.group(1))))
        .anyMatch(line -> line.contains("op=listBouquets kind=fault"));
  }

  @Test
  @DisplayName("ログインしていないと S1 に移り、確認、戻る、受け付けのアドレスを開くと S2 に移る（BR41.1、Q6）")
  void guardsAddresses() {
    HttpResponse<String> anonymous = newClient().get(NEW);
    assertThat(anonymous.statusCode()).isBetween(300, 399);
    assertThat(location(anonymous)).startsWith("/staff/login");

    for (String address :
        List.of(
            "/staff/phone-orders/check", "/staff/phone-orders/edit", "/staff/phone-orders/place")) {
      HttpResponse<String> opened = client.get(address);
      assertThat(opened.statusCode()).as(address).isEqualTo(303);
      assertThat(location(opened)).as(address).isEqualTo("/staff/orders");
    }
  }

  private static List<String> allMatches(Pattern pattern, String page) {
    return pattern.matcher(page).results().map(match -> match.group(1)).toList();
  }
}
