package com.example.bouquet.gateway;

import static com.example.bouquet.gateway.EntryClient.hiddenFields;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.example.bouquet.gateway.EntryScreenPage.ShownError;
import com.example.bouquet.ordering.OrderInputExamples;
import com.example.bouquet.ordering.application.FieldRule;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

@Tag("u4")
@DisplayName("C2 の入力の決まりと誤りの文（W29、SD24 の比べ方 (2)）")
class EntryRulesTest extends EntryTestApp {

  private static final String CONFIRM = "/order/confirm";

  /** 欄ごとの誤りの文の正本（rules の「欄ごとの誤りの文」）。種類の名前と文の組。 */
  private static final Map<String, Map<String, String>> MESSAGES = messages();

  private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Tokyo"));

  private String bouquetId;

  @BeforeEach
  void registerOne() {
    // 花材と花束の名前は重ねられないので、試験ごとに名前を変える
    bouquetId = registerBouquet("決まりを確かめる花束 " + UUID.randomUUID(), "5");
  }

  static Stream<OrderInputExamples.Row> rows() {
    return OrderInputExamples.load(TODAY).stream();
  }

  @Test
  @DisplayName("欄の data-rule-* は getInputRules の答えと同じで、data-message-* は欄ごとの誤りの文と同じ（BR28.1、SD26）")
  void writesRulesOnFields() {
    String page = newClient().get("/order?bouquetId=" + bouquetId).body();

    for (FieldRule rule : ordering.getInputRules().fields()) {
      String id = EntryScreenPage.SCREEN_IDS.get(rule.field());
      assertThat(EntryScreenPage.ruleAttributes(page, id))
          .as(id)
          .isEqualTo(expectedAttributes(rule));
    }
  }

  @ParameterizedTest
  @MethodSource("rows")
  @DisplayName("例の表のどの行も、/order/confirm に送ると、欄、誤りの種類、文が表と同じになる")
  void matchesExampleTable(OrderInputExamples.Row row) {
    EntryClient client = newClient();
    HttpResponse<String> response = confirm(client, row.values());
    String page = response.body();

    if (row.expected().isEmpty()) {
      assertThat(page).as(row.note()).contains("action=\"/order/place\"");
      assertThat(EntryScreenPage.fieldErrors(page)).isEmpty();
      return;
    }
    String period = EntryScreenPage.period(page);
    List<ShownError> expected =
        row.expected().stream()
            .map(error ->
                new ShownError(
                    EntryScreenPage.SCREEN_IDS.get(error.field()),
                    error.kind(),
                    row.messages().get(error.field()).replace("{period}", period)))
            .toList();
    assertThat(EntryScreenPage.fieldErrors(page)).as(row.note()).isEqualTo(expected);
    Map<String, String> listed = new LinkedHashMap<>();
    expected.forEach(error -> listed.put(error.id(), error.text()));
    assertThat(EntryScreenPage.errorList(page)).isEqualTo(listed);
    assertThat(page).contains(listed.size() + " か所を直してください");
  }

  @Test
  @DisplayName("HTML とスクリプトの形の文字は、欄の値に文字として入り、誤りの文と属性には入らない（SD26）")
  void showsMarkupAsText() {
    String script = "<script>alert(\"x\")</script>" + "あ".repeat(30);
    Map<String, String> values = new LinkedHashMap<>(base());
    values.put("recipient.name", script);
    values.put("recipient.phone", "<b>000</b>");
    values.put("message", "<img src=x onerror=alert(1)>");

    String page = confirm(newClient(), values).body();

    assertThat(page)
        .doesNotContain("<script>alert", "<b>000</b>", "<img src=x")
        .contains(
            "&lt;script&gt;alert(&quot;x&quot;)&lt;/script&gt;",
            "&lt;img src=x onerror=alert(1)&gt;");
    assertThat(EntryScreenPage.fieldErrors(page))
        .extracting(ShownError::kind, ShownError::text)
        .containsExactly(
            tuple("tooLong", "届け先のお名前は 50 文字までです"),
            tuple("badFormat", "届け先の電話番号は、半角の数字とハイフンで、10 桁か 11 桁の番号を入力してください（例：000-0000-0000）"));
    for (String id : EntryScreenPage.SCREEN_IDS.values()) {
      assertThat(EntryScreenPage.ruleAttributes(page, id).values())
          .noneMatch(value -> value.contains("script") || value.contains("<"));
    }
  }

  private HttpResponse<String> confirm(EntryClient client, Map<String, String> values) {
    String entry = "/order?bouquetId=" + bouquetId;
    Map<String, String> sent = new LinkedHashMap<>(hiddenFields(client.get(entry).body()));
    values.forEach((field, value) -> sent.put(EntryScreenPage.SCREEN_IDS.get(field), value));
    sent.put("_csrf", client.csrf(entry));
    return client.post(CONFIRM, sent);
  }

  private static Map<String, String> base() {
    return rows().filter(row -> row.id().equals("ok-base")).findFirst().orElseThrow().values();
  }

  private static Map<String, String> expectedAttributes(FieldRule rule) {
    Map<String, String> attributes = new LinkedHashMap<>();
    attributes.put("data-rule-required", String.valueOf(rule.required()));
    rule.maxLength().ifPresent(length -> attributes.put("data-rule-max-length", "" + length));
    rule.maxCodePoints()
        .ifPresent(points -> attributes.put("data-rule-max-code-points", "" + points));
    attributes.put("data-rule-format", rule.format());
    attributes.put("data-rule-multiline", String.valueOf(rule.multiline()));
    if (rule.format().equals("phone")) {
      attributes.put("data-rule-digits", "10 11");
    }
    MESSAGES
        .get(rule.field())
        .forEach((kind, text) -> attributes.put("data-message-" + attributeName(kind), text));
    return attributes;
  }

  private static String attributeName(String kind) {
    return kind.replaceAll("([A-Z])", "-$1").toLowerCase(Locale.ROOT);
  }

  private static Map<String, Map<String, String>> messages() {
    String phone = "は、半角の数字とハイフンで、10 桁か 11 桁の番号を入力してください（例：000-0000-0000）";
    Map<String, Map<String, String>> messages = new LinkedHashMap<>();
    messages.put("deliveryDate", Map.of("required", "届け日を選んでください"));
    messages.put("recipient.name", text("届け先のお名前", "入力してください", 50));
    messages.put("recipient.address", text("届け先の住所", "入力してください", 200));
    messages.put(
        "recipient.phone",
        ordered("required", "届け先の電話番号を入力してください", "badFormat", "届け先の電話番号" + phone));
    messages.put(
        "message",
        ordered("tooLong", "お届けメッセージは 200 文字までです", "badFormat", "お届けメッセージに使えない文字が入っています"));
    messages.put("customer.name", text("ご注文者のお名前", "入力してください", 50));
    messages.put(
        "customer.phone",
        ordered("required", "ご注文者の電話番号を入力してください", "badFormat", "ご注文者の電話番号" + phone));
    messages.put(
        "customer.email",
        ordered(
            "tooLong",
            "メールアドレスは 254 文字までです",
            "badFormat",
            "メールアドレスの形を確かめてください（例：mihon@example.com）"));
    return messages;
  }

  private static Map<String, String> text(String name, String required, int length) {
    Map<String, String> texts = new LinkedHashMap<>();
    texts.put("required", name + "を" + required);
    texts.put("tooLong", name + "は " + length + " 文字までです");
    texts.put("badFormat", name + "に使えない文字が入っています");
    return texts;
  }

  private static Map<String, String> ordered(
      String kind1, String text1, String kind2, String text2) {
    Map<String, String> texts = new LinkedHashMap<>();
    texts.put(kind1, text1);
    texts.put(kind2, text2);
    return texts;
  }
}
