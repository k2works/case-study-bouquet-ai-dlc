package com.example.bouquet.gateway;

import static com.example.bouquet.gateway.EntryClient.hiddenFields;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.ordering.OrderInputExamples;
import com.example.bouquet.ordering.application.FieldRule;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** S7 と C2 が同じ入力の決まりと誤りの文を使うこと（BR38.1、BR38.5、SD45、AC6.1.4、NFR7.35）。 */
@Tag("u8")
@DisplayName("S7 と C2 の入力の決まり")
class PhoneOrderRulesTest extends EntryTestApp {

  private static final String NEW = "/staff/phone-orders/new";
  private static final String CHECK = "/staff/phone-orders/check";
  private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Tokyo"));

  private String bouquetId;
  private EntryClient staff;

  @BeforeEach
  void prepare() {
    bouquetId =
        registerBouquet("電話の決まりを確かめる花束 " + UUID.randomUUID().toString().substring(0, 8), "5");
    staff = newClient();
    String name = "phone-rules-" + UUID.randomUUID().toString().substring(0, 8);
    staff.login(name, registerStaff(name));
  }

  static Stream<OrderInputExamples.Row> rows() {
    return OrderInputExamples.load(TODAY).stream();
  }

  @Test
  @DisplayName(
      "届け日と 7 つの入力の欄の data-rule-* と data-message-* は、C2 の欄と getInputRules の答えと同じ（BR38.1、SD45）")
  void writesSameRulesAsEntryScreen() {
    String phone = staff.get(NEW).body();
    String web = newClient().get("/order?bouquetId=" + bouquetId).body();

    for (FieldRule rule : ordering.getInputRules().fields()) {
      String id = EntryScreenPage.SCREEN_IDS.get(rule.field());
      Map<String, String> onPhone = EntryScreenPage.ruleAttributes(phone, id);
      assertThat(onPhone).as(id).isEqualTo(EntryScreenPage.ruleAttributes(web, id));
      assertThat(onPhone.get("data-rule-required")).as(id).isEqualTo("" + rule.required());
      assertThat(onPhone.get("data-rule-format")).as(id).isEqualTo(rule.format());
    }
  }

  @Test
  @DisplayName("花束の選択欄は、必須の決まりと「花束を選んでください」だけを持つ（BR38.5）")
  void writesRequiredRuleOnBouquet() {
    String page = staff.get(NEW).body();

    assertThat(EntryScreenPage.ruleAttributes(page, "bouquetId"))
        .containsExactly(
            Map.entry("data-rule-required", "true"),
            Map.entry("data-message-required", "花束を選んでください"));
  }

  @ParameterizedTest
  @MethodSource("rows")
  @DisplayName("例の表のどの行も、S7 と C2 の確認に送ると、進めるかどうか、誤りの種類、文が同じ（AC6.1.4）")
  void answersLikeEntryScreen(OrderInputExamples.Row row) {
    String phone = checkOnPhone(row.values()).body();
    String web = confirmOnWeb(row.values());

    if (row.expected().isEmpty()) {
      assertThat(phone).as(row.note()).contains("action=\"/staff/phone-orders/place\"");
      assertThat(web).as(row.note()).contains("action=\"/order/place\"");
      assertThat(EntryScreenPage.fieldErrors(phone)).as(row.note()).isEmpty();
      return;
    }
    List<EntryScreenPage.ShownError> shown = EntryScreenPage.fieldErrors(phone);
    assertThat(shown).as(row.note()).isNotEmpty().isEqualTo(EntryScreenPage.fieldErrors(web));
    assertThat(EntryScreenPage.errorList(phone)).isEqualTo(EntryScreenPage.errorList(web));
    assertThat(phone).contains(shown.size() + " か所を直してください");
  }

  @Test
  @DisplayName("HTML とスクリプトの形の文字は、確認の画面に文字のまま示される（BR42.3）")
  void showsMarkupAsText() {
    Map<String, String> values = new LinkedHashMap<>(base());
    values.put("recipient.name", "<script>alert(\"x\")</script>");
    values.put("message", "\"<img src=x onerror=alert(1)>\"");

    String page = checkOnPhone(values).body();

    assertThat(page)
        .contains("電話の注文の内容を確かめる")
        .doesNotContain("<script>alert", "<img src=x")
        .contains(
            "&lt;script&gt;alert(&quot;x&quot;)&lt;/script&gt;",
            "&quot;&lt;img src=x onerror=alert(1)&gt;&quot;");
  }

  private HttpResponse<String> checkOnPhone(Map<String, String> values) {
    Map<String, String> sent = new LinkedHashMap<>(hiddenFields(staff.get(NEW).body()));
    sent.put("bouquetId", bouquetId);
    values.forEach((field, value) -> sent.put(EntryScreenPage.SCREEN_IDS.get(field), value));
    sent.put("_csrf", staff.csrf(NEW));
    return staff.post(CHECK, sent);
  }

  private String confirmOnWeb(Map<String, String> values) {
    EntryClient client = newClient();
    String entry = "/order?bouquetId=" + bouquetId;
    Map<String, String> sent = new LinkedHashMap<>(hiddenFields(client.get(entry).body()));
    values.forEach((field, value) -> sent.put(EntryScreenPage.SCREEN_IDS.get(field), value));
    sent.put("_csrf", client.csrf(entry));
    return client.post("/order/confirm", sent).body();
  }

  private static Map<String, String> base() {
    return rows().filter(row -> row.id().equals("ok-base")).findFirst().orElseThrow().values();
  }
}
