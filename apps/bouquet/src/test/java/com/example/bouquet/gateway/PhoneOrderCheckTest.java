package com.example.bouquet.gateway;

import static com.example.bouquet.gateway.EntryClient.hiddenFields;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.ordering.OrderInputExamples;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** S7 の確認と、入力に戻る操作（W47 の 1 から 6、BR38.2 から BR38.4、BR39.1、BR39.6、AC6.1.3）。 */
@Tag("u8")
@DisplayName("S7 の確認と戻る操作")
class PhoneOrderCheckTest extends EntryTestApp {

  private static final String NEW = "/staff/phone-orders/new";
  private static final String CHECK = "/staff/phone-orders/check";
  private static final String EDIT = "/staff/phone-orders/edit";
  private static final String CHOOSE_BOUQUET = "花束を選んでください";
  private static final String NOT_ORDERABLE = "この花束は、いま注文できません";
  private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("M/d");
  private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Tokyo"));

  private EntryClient staff;
  private String bouquetId;
  private String bouquetName;

  @BeforeEach
  void prepare() {
    bouquetName = "電話で確かめる花束 " + UUID.randomUUID().toString().substring(0, 8);
    bouquetId = registerBouquet(bouquetName, "5");
    staff = newClient();
    String name = "phone-check-" + UUID.randomUUID().toString().substring(0, 8);
    staff.login(name, registerStaff(name));
  }

  @Test
  @DisplayName("花束を選ばずにほかの欄も誤ると、「花束を選んでください」が一覧の最初で、ほかの誤りが続く（BR38.2）")
  void listsMissingBouquetFirst() {
    Map<String, String> sent = valid("");
    sent.put("recipientName", "");

    String page = check(sent).body();

    assertThat(
            EntryScreenPage.errorList(page).entrySet().stream().map(Map.Entry::getValue).toList())
        .containsExactly(CHOOSE_BOUQUET, "届け先のお名前を入力してください");
    assertThat(page).contains("2 か所を直してください").doesNotContain(NOT_ORDERABLE);
  }

  @Test
  @DisplayName("花束だけを選ばないと、「花束を選んでください」だけを示し、「いま注文できません」は出さない（BR38.2）")
  void showsOnlyMissingBouquet() {
    for (String sentId : List.of("", "x", bouquetId.toUpperCase(Locale.ROOT))) {
      String page = check(valid(sentId)).body();

      assertThat(EntryScreenPage.errorList(page))
          .as(sentId)
          .containsExactly(Map.entry("bouquetId", CHOOSE_BOUQUET));
      assertThat(page)
          .as(sentId)
          .contains("1 か所を直してください", "誤り：" + CHOOSE_BOUQUET)
          .doesNotContain(NOT_ORDERABLE);
    }
  }

  @Test
  @DisplayName("届け先のお名前を空にすると、一覧と欄の下に文を示し、入力を残す（AC6.1.3）")
  void showsMissingName() {
    Map<String, String> sent = valid(bouquetId);
    sent.put("recipientName", "");

    String page = check(sent).body();

    assertThat(EntryScreenPage.errorList(page))
        .containsExactly(Map.entry("recipientName", "届け先のお名前を入力してください"));
    assertThat(EntryScreenPage.fieldErrors(page))
        .extracting(EntryScreenPage.ShownError::id)
        .containsExactly("recipientName");
    assertThat(page)
        .contains("1 か所を直してください", "value=\"" + sent.get("customerName") + "\"")
        .containsPattern("<option value=\"" + bouquetId + "\" selected");
  }

  @Test
  @DisplayName("注文日の 2 日後の届け日は、範囲を示して受け付けない（BR38.4、AC6.1.3）")
  void refusesEarlyDate() {
    Map<String, String> sent = valid(bouquetId);
    sent.put("deliveryDate", TODAY.plusDays(2).toString());

    assertThat(check(sent).body())
        .contains(
            "届け日は、"
                + SHORT.format(TODAY.plusDays(3))
                + " から "
                + SHORT.format(TODAY.plusDays(30))
                + " までの日を選んでください");
  }

  @Test
  @DisplayName("選んだ花束が「出さない」になっていると、花束を選ばれていない状態にし、入力を残して選び直してもらう（BR38.2）")
  void asksToChooseAgainWhenUnlisted() {
    database
        .sql("UPDATE bouquet SET listed = FALSE WHERE bouquet_id = :id")
        .param("id", bouquetId)
        .update();
    Map<String, String> sent = valid(bouquetId);

    String page = check(sent).body();

    assertThat(EntryScreenPage.errorList(page))
        .containsExactly(Map.entry("bouquetId", "この花束は、いま注文できません。別の花束を選んでください"));
    assertThat(page)
        .contains("value=\"" + sent.get("customerName") + "\"")
        .doesNotContain("value=\"" + bouquetId + "\"")
        .containsPattern("<option value=\"\" selected");
  }

  @Test
  @DisplayName("ok なら確認の画面に、C3 と同じ項目、支払いの案内、2 つのボタンをこの順に示す（BR39.1、RD60）")
  void showsConfirmation() {
    Map<String, String> sent = valid(bouquetId);
    sent.put("message", "");
    sent.put("customerEmail", "");

    HttpResponse<String> response = check(sent);
    String page = response.body();

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(page)
        .contains(
            "電話の注文の内容を確かめる",
            bouquetName,
            "5,500 円（税込）",
            sent.get("recipientName") + " 様",
            sent.get("customerName") + " 様",
            "メールアドレス：なし",
            "お支払い方法は、電話でご案内ください")
        .containsPattern("<main[^>]*data-answer-screen");
    assertThat(page.indexOf("この内容で受け付ける")).isPositive().isLessThan(page.indexOf("入力に戻って直す"));
    assertThat(hiddenFields(page)).containsEntry("submissionKey", sent.get("submissionKey"));
  }

  @Test
  @DisplayName("「入力に戻って直す」で、入力、印、選んだ花束を残した入力の画面に戻り、何も保存しない（BR39.1）")
  void returnsToEntry() {
    Map<String, String> sent = valid(bouquetId);
    int before = orders();
    String confirmation = check(sent).body();

    HttpResponse<String> back = staff.sendBack(confirmation, EDIT, Map.of("purpose", "edit"));

    assertThat(back.statusCode()).isEqualTo(200);
    assertThat(back.body())
        .contains("電話の注文を入力する", "value=\"" + sent.get("recipientName") + "\"")
        .containsPattern("<option value=\"" + bouquetId + "\" selected");
    assertThat(hiddenFields(back.body())).containsEntry("submissionKey", sent.get("submissionKey"));
    assertThat(orders()).isEqualTo(before);
  }

  @Test
  @DisplayName("確認の故障は、文と番号を示し、入力を残す。戻る操作の故障は、文と番号を示し、確認の画面のまま（BR39.6）")
  void explainsFaults() {
    Map<String, String> sent = valid(bouquetId);

    HttpResponse<String> checkFailed = whileBouquetReadingBreaks(() -> check(sent));
    assertThat(checkFailed.statusCode()).isEqualTo(500);
    assertThat(checkFailed.body())
        .contains("確認に進めませんでした。もう一度お試しください", "value=\"" + sent.get("recipientName") + "\"")
        .containsPattern("問い合わせの番号：[0-9a-z]{8}");

    String confirmation = check(sent).body();
    HttpResponse<String> editFailed =
        whileBouquetListBreaks(() -> staff.sendBack(confirmation, EDIT, Map.of("purpose", "edit")));
    assertThat(editFailed.statusCode()).isEqualTo(500);
    assertThat(editFailed.body())
        .contains("入力の画面を開けませんでした。もう一度お試しください", "電話の注文の内容を確かめる")
        .containsPattern("問い合わせの番号：[0-9a-z]{8}");
  }

  @Test
  @DisplayName("誤りや断りを示すときに「出す」の花束を読めなければ、確認の故障と同じく文と番号を示し、入力を残す（BR39.6）")
  void explainsUnreadableBouquetsWithErrors() {
    Map<String, String> wrongName = valid(bouquetId);
    wrongName.put("recipientName", "");
    Map<String, String> noBouquet = valid("");
    String unlisted =
        registerBouquet("出さない花束 " + UUID.randomUUID().toString().substring(0, 8), "5");
    database
        .sql("UPDATE bouquet SET listed = FALSE WHERE bouquet_id = :id")
        .param("id", unlisted)
        .update();
    Map<String, String> notOrderable = valid(unlisted);

    for (Map<String, String> sent : List.of(wrongName, noBouquet, notOrderable)) {
      HttpResponse<String> failed = whileBouquetListBreaks(() -> check(sent));

      assertThat(failed.statusCode()).as(sent.get("bouquetId")).isEqualTo(500);
      assertThat(failed.body())
          .as(sent.get("bouquetId"))
          .contains("確認に進めませんでした。もう一度お試しください", "value=\"" + sent.get("customerName") + "\"")
          .containsPattern("問い合わせの番号：[0-9a-z]{8}");
      assertThat(hiddenFields(failed.body()))
          .containsEntry("submissionKey", sent.get("submissionKey"));
    }
  }

  /** 例の表の正しい入力に、花束と、開いた画面の印を足す。 */
  private Map<String, String> valid(String bouquet) {
    Map<String, String> sent = new LinkedHashMap<>(hiddenFields(staff.get(NEW).body()));
    sent.put("bouquetId", bouquet);
    OrderInputExamples.load(TODAY).stream()
        .filter(row -> row.id().equals("ok-base"))
        .findFirst()
        .orElseThrow()
        .values()
        .forEach((field, value) -> sent.put(EntryScreenPage.SCREEN_IDS.get(field), value));
    return sent;
  }

  private HttpResponse<String> check(Map<String, String> sent) {
    Map<String, String> withToken = new LinkedHashMap<>(sent);
    withToken.put("_csrf", staff.csrf(NEW));
    return staff.post(CHECK, withToken);
  }

  private int orders() {
    return database.sql("SELECT COUNT(*) FROM orders").query(Integer.class).single();
  }
}
