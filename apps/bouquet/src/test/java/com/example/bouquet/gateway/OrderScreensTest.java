package com.example.bouquet.gateway;

import static com.example.bouquet.gateway.EntryClient.hiddenFields;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.productcatalog.application.BouquetInput;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u1")
@DisplayName("C1 から C4 の受け付け")
class OrderScreensTest extends EntryTestApp {

  private static final String CONFIRM = "/order/confirm";
  private static final String PLACE = "/order/place";
  private static final String NOT_COMPLETED = "注文は完了していません";
  private static final String NOT_ORDERABLE = "この花束は、いま注文できません";
  private static final Pattern OPTION = Pattern.compile("<option value=\"(\\d{4}-\\d\\d-\\d\\d)\"");
  private static final Pattern ORDER_NUMBER = Pattern.compile("A-\\d{4}");

  private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Tokyo"));

  @Test
  @DisplayName("C1 は、ログインなしで「出す」の花束の名前と税込みの価格だけを示す（BR2.2、AC2.1.3）")
  void showsOnlyListedBouquets() {
    String listed = registerBouquet("一覧に出る花束", "5");
    BouquetInput.Line line = new BouquetInput.Line(registerMaterial("隠した花材"), "5");
    catalog.registerBouquet(new BouquetInput("隠した花束", "7777", List.of(line), false));

    HttpResponse<String> response = newClient().get("/");

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body())
        .contains("花束を選ぶ", "一覧に出る花束", "5,500 円（税込）", "/order?bouquetId=" + listed)
        .doesNotContain("隠した", "7,777", "/staff", "ログイン");
  }

  @Test
  @DisplayName("C1 で花束を読めなければ、もう一度試す操作と問い合わせの番号を示す")
  void explainsUnreadableBouquets() {
    HttpResponse<String> response = whileBouquetsAreBroken(() -> newClient().get("/"));

    assertThat(response.statusCode()).isEqualTo(500);
    assertThat(response.body())
        .contains("花束を読み込めませんでした。もう一度お試しください")
        .containsPattern("問い合わせの番号：[0-9a-z]{8}");
    // U4 の OD8 で、記録の操作の名前を listBouquets にした
    assertThat(log()).contains("op=listBouquets kind=fault");
  }

  @Test
  @DisplayName("C2 は、選べる 28 日を曜日付きで示し、支払いの欄を置かない。開くたびに新しい印を作る（BR3.2、BR3.5、AC2.2.6）")
  void showsEntryScreen() {
    String address = "/order?bouquetId=" + registerBouquet("入力する花束", "5");
    EntryClient client = newClient();

    String page = client.get(address).body();

    assertThat(page)
        .contains("注文の内容を入力する", "入力する花束", "5,500 円（税込）", "お支払い方法は店からご案内します。")
        .doesNotContain("カード", "cc-number");
    assertThat(allMatches(OPTION, page))
        .hasSize(28)
        .startsWith(today.plusDays(3).toString())
        .endsWith(today.plusDays(30).toString());
    assertThat(page).containsPattern("\\d{4}/\\d\\d/\\d\\d（[月火水木金土日]）");
    String key = hiddenFields(page).get("submissionKey");
    assertThat(key).matches("[0-9a-f]{32}");
    assertThat(hiddenFields(client.get(address).body()).get("submissionKey")).isNotEqualTo(key);
  }

  @Test
  @DisplayName("「出さない」花束と、ない花束は、C2 を開いても注文できない")
  void refusesEntryForUnavailableBouquet() {
    String hidden = registerBouquet("途中で隠す花束", "5");
    hide(hidden);

    for (String address : List.of("/order?bouquetId=" + hidden, "/order?bouquetId=x", "/order")) {
      HttpResponse<String> response = newClient().get(address);
      assertThat(response.statusCode()).as(address).isEqualTo(404);
      assertThat(response.body())
          .contains(NOT_ORDERABLE, "花束を選び直す")
          .doesNotContain("途中で隠す花束", "recipientName");
    }
  }

  @Test
  @DisplayName("欠けている欄をまとめて示し、入力と印を残す（AC2.2.3）")
  void showsMissingFields() {
    Visit visit = new Visit(registerBouquet("欠けている花束", "5"));
    String key = visit.fields.get("submissionKey");
    visit.fields.put("deliveryDate", "");
    visit.fields.put("recipientName", "　");
    visit.fields.put("customerPhone", "");

    HttpResponse<String> response = visit.confirm();

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body())
        .contains(
            "3 か所を直してください",
            "届け日を選んでください",
            "届け先のお名前を入力してください",
            "ご注文者の電話番号を入力してください",
            "href=\"#recipientName\"",
            "aria-describedby=\"recipientName-error\"",
            "目印の住所</textarea>",
            "value=\"目印の注文者\"",
            key)
        // U4 から、誤りの文は欄の属性（data-message-required）にも書き出すので、誤りの一覧と欄の下の文がないことで確かめる
        .doesNotContain("href=\"#recipientAddress\"", "id=\"recipientAddress-error\"");
  }

  @Test
  @DisplayName("選べない届け日は、選べる範囲を示して選び直してもらう（BR3.2）")
  void showsDateOutOfRange() {
    Visit visit = new Visit(registerBouquet("早すぎる花束", "5"));
    visit.fields.put("deliveryDate", today.plusDays(2).toString());

    assertThat(visit.confirm().body())
        .contains("1 か所を直してください")
        .containsPattern("届け日は、\\d+/\\d+ から \\d+/\\d+ までの日を選んでください");
  }

  @Test
  @DisplayName("確認に進むときに「出さない」になっていたら、C2 にとどまり、入力を残して理由を示す（RD5）")
  void staysOnEntryScreenWhenNotOrderable() {
    Visit visit = new Visit(registerBouquet("確認の前に隠す花束", "5"));
    hide(visit.bouquetId);

    HttpResponse<String> response = visit.confirm();

    assertThat(response.statusCode()).isEqualTo(409);
    assertThat(response.body())
        .contains("注文の内容を入力する", NOT_ORDERABLE, "花束を選び直す", "value=\"目印の届け先\"");
  }

  @Test
  @DisplayName("確認に進むときに故障したら、C2 にとどまり、入力と印を残して問い合わせの番号を示す（RD5）")
  void staysOnEntryScreenOnFault() {
    Visit visit = new Visit(registerBouquet("確認で故障する花束", "5"));

    HttpResponse<String> response = whileBouquetsAreBroken(visit::confirm);

    assertThat(response.statusCode()).isEqualTo(500);
    assertThat(response.body())
        .contains("注文の内容を入力する", "もう一度お試しください", "value=\"目印の届け先\"")
        .contains(visit.fields.get("submissionKey"))
        .containsPattern("問い合わせの番号：[0-9a-z]{8}");
    assertThat(log()).contains("op=checkOrder kind=fault").doesNotContain("目印の");
  }

  @Test
  @DisplayName("C3 は、入力した内容と価格を 1 画面に文字のまま示し、まだ何も保存しない（BR3.4、AC2.3.1）")
  void showsConfirmation() {
    Visit visit = new Visit(registerBouquet("確かめる花束", "5"));
    visit.fields.put("message", "<b>おめでとう</b>");
    visit.fields.put("customerEmail", "");
    long before = orders();

    HttpResponse<String> response = visit.confirm();

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body())
        .contains("内容を確認する", "確かめる花束", "5,500 円（税込）", "この内容で注文する")
        .contains("目印の届け先", "目印の住所", "目印の注文者", "&lt;b&gt;おめでとう&lt;/b&gt;")
        .containsPattern("メールアドレス：\\s*なし")
        .containsPattern("\\d{4}/\\d\\d/\\d\\d（[月火水木金土日]）")
        .doesNotContain("<b>", NOT_COMPLETED);
    assertThat(orders()).isEqualTo(before);
  }

  @Test
  @DisplayName("確定すると、受注番号、花束、届け日、店の連絡先を示す。個人情報は、返事にも記録にも出さない（BR9.1、NFR8.1）")
  void placesOrder() {
    Visit visit = new Visit(registerBouquet("確定する花束", "5"));
    visit.confirm();
    long before = orders();

    HttpResponse<String> response = visit.place();

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body())
        .contains("ご注文を受け付けました", "確定する花束", "000-0000-0000", "確認のメールは送られません")
        .containsPattern("\\d{4}/\\d\\d/\\d\\d（[月火水木金土日]）")
        .doesNotContain("目印", "先に送った内容");
    assertThat(orders()).isEqualTo(before + 1);
    assertThat(log())
        .contains("op=placeOrder kind=done order=" + orderNumber(response))
        .doesNotContain("目印", visit.fields.get("submissionKey"));
    assertThat(response.request().uri().toString()).endsWith(PLACE);
  }

  @Test
  @DisplayName("同じ画面から送り直すと、同じ受注番号を示す。直した内容なら、入っていないことも示す（BR4.1、BR4.2、AC2.4.2）")
  void returnsSameOrderWhenSentAgain() {
    Visit visit = new Visit(registerBouquet("送り直す花束", "5"));
    visit.fields.put("message", "1 行目\n2 行目");
    visit.confirm();
    long before = orders();
    String number = orderNumber(visit.place());

    HttpResponse<String> again = visit.place();
    visit.fields.put("recipientAddress", "直した住所");
    HttpResponse<String> corrected = visit.place();

    assertThat(orderNumber(again)).isEqualTo(number);
    assertThat(again.body()).doesNotContain("先に送った内容");
    assertThat(orderNumber(corrected)).isEqualTo(number);
    assertThat(corrected.body())
        .contains("先に送った内容で、注文を受け付けています。直した内容は入っていません。変えたいときは店へご連絡ください")
        .doesNotContain("直した住所", "目印");
    assertThat(orders()).isEqualTo(before + 1);
  }

  @Test
  @DisplayName("確認のあとに価格、「出さない」、届け日が変わっていたら、受注を作らず、理由と選び直す操作を示す（BR4.3、AC2.4.3）")
  void refusesChangedOrder() {
    final long before = orders();
    Visit price = new Visit(registerBouquet("値上げする花束", "5"));
    price.confirm();
    database
        .sql("UPDATE bouquet SET price = 6000 WHERE bouquet_id = :id")
        .param("id", price.bouquetId)
        .update();
    Visit hidden = new Visit(registerBouquet("確認のあとに隠す花束", "5"));
    hidden.confirm();
    hide(hidden.bouquetId);
    Visit date = new Visit(registerBouquet("間に合わない花束", "5"));
    date.confirm();
    date.fields.put("deliveryDate", today.plusDays(2).toString());
    Visit blank = new Visit(registerBouquet("欄を消した花束", "5"));
    blank.confirm();
    blank.fields.put("customerName", "");

    assertRefused(price.place(), "確認している間に、花束の内容が変わりました");
    assertRefused(hidden.place(), NOT_ORDERABLE);
    assertRefused(date.place(), "届け日を選び直してください");
    // 入力の誤りは、誤りを示した C2 で答える（U4 の BR24.6）
    assertRefused(blank.place(), "1 か所を直してください");
    assertThat(orders()).isEqualTo(before);
  }

  @Test
  @Tag("u3")
  @DisplayName("確定の途中で故障したら、入力と印を残して示し、もう一度押せば受注が 1 件できる（NFR11）")
  void keepsConfirmationOnFault() {
    // 花材の名前は重ねられないので（RD26）、ほかの試験の花材と違う名前にする
    Visit visit = new Visit(registerBouquet("確定で故障する花束", "13"));
    visit.confirm();
    final long before = orders();

    HttpResponse<String> response = whileRejecting13("required_material", "quantity", visit::place);

    assertThat(response.statusCode()).isEqualTo(500);
    assertThat(response.body())
        .contains(NOT_COMPLETED, "もう一度お試しください", "目印の届け先", "この内容で注文する")
        .containsPattern("問い合わせの番号：[0-9a-z]{8}");
    assertThat(log()).contains("op=placeOrder kind=fault").doesNotContain("目印");
    visit.take(response);
    assertThat(visit.place().statusCode()).isEqualTo(200);
    assertThat(orders()).isEqualTo(before + 1);
  }

  @Test
  @DisplayName("形の違う印は、確認でも確定でも断り、欄の名前だけを記録する")
  void refusesMalformedKey() {
    Visit visit = new Visit(registerBouquet("印を変えた花束", "5"));
    visit.confirm();
    visit.fields.put("submissionKey", "目印の印");

    assertThat(visit.confirm().statusCode()).isEqualTo(400);
    assertThat(visit.place().statusCode()).isEqualTo(400);
    assertThat(log())
        .contains("op=placeOrder kind=malformed fields=submissionKey")
        .doesNotContain("目印の印");
  }

  @Test
  @DisplayName("確認と完了の画面のアドレスを開いても、C1 に移るだけで、ほかの人の注文は見えない（NFR8.2）")
  void neverOpensOrdersByAddress() {
    Visit visit = new Visit(registerBouquet("見られない花束", "5"));
    visit.confirm();
    visit.place();

    for (EntryClient client : List.of(newClient(), visit.client)) {
      for (String address : List.of(CONFIRM, PLACE)) {
        HttpResponse<String> response = client.get(address);
        assertThat(response.statusCode()).isEqualTo(303);
        assertThat(location(response)).isEqualTo("/");
        assertThat(response.body()).isEmpty();
      }
    }
  }

  private static void assertRefused(HttpResponse<String> response, String reason) {
    assertThat(response.statusCode()).as(reason).isEqualTo(409);
    assertThat(response.body()).contains(reason, "目印の届け先").doesNotContain("ご注文を受け付けました");
    // 答えごとの画面と置く操作は、U4 の PlacementAnswersTest で確かめる
  }

  private void hide(String bouquetId) {
    database
        .sql("UPDATE bouquet SET listed = FALSE WHERE bouquet_id = :id")
        .param("id", bouquetId)
        .update();
  }

  /** 花束の表を一時的に使えなくし、保存先の故障を起こす。 */
  private <T> T whileBouquetsAreBroken(Supplier<T> operation) {
    database.sql("ALTER TABLE bouquet RENAME TO bouquet_away").update();
    try {
      return operation.get();
    } finally {
      database.sql("ALTER TABLE bouquet_away RENAME TO bouquet").update();
    }
  }

  private long orders() {
    return database.sql("SELECT COUNT(*) FROM orders").query(Long.class).single();
  }

  private static String orderNumber(HttpResponse<String> response) {
    List<String> numbers = new ArrayList<>();
    Matcher matcher = ORDER_NUMBER.matcher(response.body());
    while (matcher.find()) {
      numbers.add(matcher.group());
    }
    assertThat(numbers).as("受注番号がある").hasSize(1);
    return numbers.getFirst();
  }

  private static List<String> allMatches(Pattern pattern, String page) {
    return pattern.matcher(page).results().map(match -> match.group(1)).toList();
  }

  /** 1 人の得意先。花束の花材は 1 種類なので、同じ名前の欄は 1 つずつしかない。 */
  private final class Visit {

    private final EntryClient client = newClient();
    private final String bouquetId;
    private final String entry;
    private final Map<String, String> fields = new LinkedHashMap<>();

    private Visit(String bouquetId) {
      this.bouquetId = bouquetId;
      this.entry = "/order?bouquetId=" + bouquetId;
      fields.putAll(hiddenFields(client.get(entry).body()));
      fields.put("deliveryDate", today.plusDays(3).toString());
      fields.put("recipientName", "目印の届け先");
      fields.put("recipientAddress", "目印の住所");
      fields.put("recipientPhone", "000-0000-0011");
      fields.put("message", "目印のメッセージ");
      fields.put("customerName", "目印の注文者");
      fields.put("customerPhone", "000-0000-0012");
      fields.put("customerEmail", "mejirushi@example.com");
    }

    /** 確認に進む。進めたら、C3 の見えない欄だけを、次に送る値にする。 */
    private HttpResponse<String> confirm() {
      HttpResponse<String> response = send(CONFIRM);
      if (response.body().contains("action=\"" + PLACE + "\"")) {
        take(response);
      }
      return response;
    }

    private void take(HttpResponse<String> response) {
      fields.clear();
      fields.putAll(hiddenFields(response.body()));
    }

    private HttpResponse<String> place() {
      return send(PLACE);
    }

    private HttpResponse<String> send(String address) {
      Map<String, String> sent = new LinkedHashMap<>(fields);
      sent.put("_csrf", client.csrf(entryForToken()));
      return client.post(address, sent);
    }

    /** 操作の確かめの値は、どの画面のものでもよい。花束を隠したあとは S1 のものを使う。 */
    private String entryForToken() {
      return client.get(entry).body().contains("_csrf") ? entry : "/staff/login";
    }
  }
}
