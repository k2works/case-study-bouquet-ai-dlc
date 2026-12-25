package com.example.bouquet.ordering.domain;

import static com.example.bouquet.shared.FieldError.badFormat;
import static com.example.bouquet.shared.FieldError.required;
import static com.example.bouquet.shared.FieldError.tooLong;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.shared.FieldError;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("u4")
@DisplayName("注文の入力の決まり")
class OrderInputRulesTest {

  private static final String RECIPIENT_NAME = "recipient.name";
  private static final String RECIPIENT_ADDRESS = "recipient.address";
  private static final String RECIPIENT_PHONE = "recipient.phone";
  private static final String MESSAGE = "message";
  private static final String CUSTOMER_NAME = "customer.name";
  private static final String CUSTOMER_PHONE = "customer.phone";
  private static final String CUSTOMER_EMAIL = "customer.email";

  /** 1 つの文字に、結合する記号を 3 つ重ねたもの。見た目の 1 文字で、符号の数は 4。 */
  private static final String HEAVY = "e\u0301\u0301\u0301";

  @Nested
  @DisplayName("文字の欄（名前、住所、メッセージ）")
  class TextFields {

    @ParameterizedTest
    @CsvSource({
      "recipient.name, 50",
      "customer.name, 50",
      "recipient.address, 200",
      "message, 200"
    })
    @DisplayName("上限ちょうどは受け付け、1 文字超えると tooLong。上限の値を添える（BR23.1、AC2.2.5）")
    void limitsLength(String field, int limit) {
      assertThat(check(field, "あ".repeat(limit))).isEmpty();
      assertThat(check(field, "あ".repeat(limit + 1))).contains(tooLong(field, limit));
    }

    @Test
    @DisplayName("見た目の 1 文字を 1 と数える。絵文字の合わせ字と国旗も 1 文字（BR23.1）")
    void countsGraphemes() {
      String family = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67";
      String flag = "\uD83C\uDDEF\uD83C\uDDF5";

      assertThat(check(RECIPIENT_NAME, "あ".repeat(48) + family + flag)).isEmpty();
      assertThat(check(RECIPIENT_NAME, "あ".repeat(49) + family + flag))
          .contains(tooLong(RECIPIENT_NAME, 50));
    }

    @Test
    @DisplayName("改行も 1 文字と数える。改行を 2 つ含む 200 文字のメッセージは受け付ける（W29）")
    void countsLineBreaks() {
      String twoBreaks = "あ".repeat(66) + "\n" + "あ".repeat(66) + "\n" + "あ".repeat(66);

      assertThat(twoBreaks).hasSize(200);
      assertThat(check(MESSAGE, twoBreaks)).isEmpty();
      assertThat(check(RECIPIENT_ADDRESS, twoBreaks + "あ"))
          .contains(tooLong(RECIPIENT_ADDRESS, 200));
    }

    @Test
    @DisplayName("符号の数が上限の 4 倍を超えると、見た目の文字数が上限の中でも tooLong（BR23.1、Q10）")
    void limitsCodePoints() {
      assertThat(check(RECIPIENT_NAME, HEAVY.repeat(50))).isEmpty();
      assertThat(check(RECIPIENT_NAME, HEAVY.repeat(49) + HEAVY + "\u0301"))
          .contains(tooLong(RECIPIENT_NAME, 50));
      assertThat(check(MESSAGE, HEAVY.repeat(200))).isEmpty();
      assertThat(check(MESSAGE, HEAVY.repeat(199) + HEAVY + "\u0301"))
          .contains(tooLong(MESSAGE, 200));
    }

    @ParameterizedTest
    @ValueSource(strings = {"\t", "\n", "\r", "\u0000", "\u001f", "\u007f", "\u0085", "\u009f"})
    @DisplayName("名前の中の改行と制御の文字（Cc）は badFormat。CR だけの改行も LF にそろえてから当たる（BR23.4）")
    void refusesControlInNames(String control) {
      assertThat(check(RECIPIENT_NAME, "見本" + control + "花子")).contains(badFormat(RECIPIENT_NAME));
      assertThat(check(CUSTOMER_NAME, "見本" + control + "花子")).contains(badFormat(CUSTOMER_NAME));
    }

    @ParameterizedTest
    @ValueSource(strings = {"\u2028", "\u2029"})
    @DisplayName("行と段落の区切り（Zl、Zp）は、どの欄でも badFormat（BR23.4）")
    void refusesLineAndParagraphSeparators(String separator) {
      for (String field : List.of(RECIPIENT_NAME, RECIPIENT_ADDRESS, MESSAGE, CUSTOMER_NAME)) {
        assertThat(check(field, "1 行目" + separator + "2 行目")).as(field).contains(badFormat(field));
      }
    }

    @Test
    @DisplayName("住所とメッセージは改行を受け付け、改行のほかの制御の文字は受け付けない（BR23.4）")
    void acceptsLineBreaksOnlyInAddressAndMessage() {
      assertThat(check(RECIPIENT_ADDRESS, "架空県見本市 1-2-3\r\n見本ビル 4 階")).isEmpty();
      assertThat(check(MESSAGE, "おめでとう\rございます")).isEmpty();
      assertThat(check(RECIPIENT_ADDRESS, "架空県\t見本市")).contains(badFormat(RECIPIENT_ADDRESS));
      assertThat(check(MESSAGE, "おめでとう\u0085ございます")).contains(badFormat(MESSAGE));
    }

    @ParameterizedTest
    @ValueSource(strings = {"\u200b", "\u200d", "\ufeff", "\u200e"})
    @DisplayName("幅のない文字（Cf）は、文字として受け付ける（BR23.4、Q4）")
    void acceptsFormatCharacters(String zeroWidth) {
      assertThat(check(RECIPIENT_NAME, "見本" + zeroWidth + "花子")).isEmpty();
      assertThat(check(MESSAGE, zeroWidth)).isEmpty();
    }

    @Test
    @DisplayName("必須の欄が空か White_Space だけなら required。メッセージは空でよい（BR23.5、BR23.6）")
    void requiresNames() {
      assertThat(check(RECIPIENT_NAME, "\u3000\u00a0")).contains(required(RECIPIENT_NAME));
      assertThat(check(RECIPIENT_ADDRESS, "\n\u2028")).contains(required(RECIPIENT_ADDRESS));
      assertThat(check(CUSTOMER_NAME, "")).contains(required(CUSTOMER_NAME));
      assertThat(check(MESSAGE, "\u3000\r\n")).isEmpty();
    }

    @Test
    @DisplayName("1 つの欄には誤りを 1 つだけ。tooLong を badFormat より先に返す（BR23.5）")
    void returnsOneErrorPerField() {
      assertThat(check(RECIPIENT_NAME, "\t" + "あ".repeat(51) + "\tあ"))
          .contains(tooLong(RECIPIENT_NAME, 50));
    }
  }

  @Nested
  @DisplayName("電話番号")
  class Phones {

    @ParameterizedTest
    @ValueSource(
        strings = {
          "03-1234-5678",
          "0312345678",
          "09012345678",
          "090-1234-5678",
          "0-3-1-2-3-4-5-6-7-8",
          "0-9-0-1-2-3-4-5-6-78",
          "----------0312345678",
          " 03-1234-5678\u3000"
        })
    @DisplayName("半角の数字とハイフンだけで、数字が 10 個か 11 個、全体が 20 文字までなら受け付ける。ハイフンの位置と数は見ない（BR23.2、W29）")
    void acceptsPhones(String phone) {
      assertThat(check(RECIPIENT_PHONE, phone)).isEmpty();
      assertThat(check(CUSTOMER_PHONE, phone)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
          "090-1234-56789",
          "03-1234-567",
          "０３-１２３４-５６７８",
          "03－1234－5678",
          "03ー1234ー5678",
          "03 1234 5678",
          "03-1234-5678a",
          "(03)1234-5678",
          "+81-3-1234-5678",
          "0-9-0-1-2-3-4-5-6-7-8",
          "-----------0312345678",
          "03-1234-\n5678"
        })
    @DisplayName("ほかの文字を含むか、数字の数が違うか、全体が 21 文字以上なら badFormat。21 文字以上も tooLong にしない（BR23.2、W29）")
    void refusesMalformedPhones(String phone) {
      assertThat(check(RECIPIENT_PHONE, phone)).contains(badFormat(RECIPIENT_PHONE));
      assertThat(check(CUSTOMER_PHONE, phone)).contains(badFormat(CUSTOMER_PHONE));
    }

    @Test
    @DisplayName("空か White_Space だけなら required（U1 の BR3.1）")
    void requiresPhones() {
      assertThat(check(RECIPIENT_PHONE, "\u00a0")).contains(required(RECIPIENT_PHONE));
      assertThat(check(CUSTOMER_PHONE, "")).contains(required(CUSTOMER_PHONE));
    }
  }

  @Nested
  @DisplayName("メールアドレス")
  class Emails {

    @ParameterizedTest
    @ValueSource(
        strings = {"mihon@example.com", "mihon@localhost", "見本@例え.jp", "mihon.mihon+1@example.com"})
    @DisplayName("@ を 1 つ含み、前後が空でなく、空白を含まなければ受け付ける。全角の文字と「.」の有無は見ない（BR23.3、Q3）")
    void acceptsEmails(String email) {
      assertThat(check(CUSTOMER_EMAIL, email)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
          "mihon@@example.com",
          "mihon@example@com",
          "@example.com",
          "mihon@",
          "mihonexample.com",
          "mi hon@example.com",
          "mihon@exa\u3000mple.com",
          "mihon@exa\u00a0mple.com",
          "mihon@exa\tmple.com",
          "mihon@exa\nmple.com",
          "mihon@exa\u0001mple.com",
          "mihon@exa\u2028mple.com"
        })
    @DisplayName("@ が 1 つでない、前か後が空、空白か制御の文字を含むなら badFormat（BR23.3、W29）")
    void refusesMalformedEmails(String email) {
      assertThat(check(CUSTOMER_EMAIL, email)).contains(badFormat(CUSTOMER_EMAIL));
    }

    @Test
    @DisplayName("254 文字までは受け付け、255 文字なら tooLong。符号の数が 1,016 を超えても tooLong（BR23.3、W29）")
    void limitsLength() {
      String domain = "@example.com";
      String longest = "a".repeat(254 - domain.length()) + domain;

      assertThat(check(CUSTOMER_EMAIL, longest)).isEmpty();
      assertThat(check(CUSTOMER_EMAIL, "a" + longest)).contains(tooLong(CUSTOMER_EMAIL, 254));
      assertThat(check(CUSTOMER_EMAIL, HEAVY.repeat(126) + "@" + HEAVY.repeat(127))).isEmpty();
      assertThat(
              check(
                  CUSTOMER_EMAIL,
                  HEAVY.repeat(126) + "@" + HEAVY.repeat(126) + HEAVY + "\u0301\u0301\u0301\u0301"))
          .contains(tooLong(CUSTOMER_EMAIL, 254));
    }

    @Test
    @DisplayName("空か White_Space だけなら、確かめない（任意の欄）。前後の空白は除いてから確かめる（BR23.3、BR23.6）")
    void skipsEmptyEmail() {
      assertThat(check(CUSTOMER_EMAIL, "")).isEmpty();
      assertThat(check(CUSTOMER_EMAIL, "\u3000\u00a0")).isEmpty();
      assertThat(check(CUSTOMER_EMAIL, "\u00a0mihon@example.com\u3000")).isEmpty();
    }
  }

  @Test
  @DisplayName("機能の設計の W29 の例の表の 13 行が、表のとおりになる（W29）")
  void followsW29Examples() {
    String twoBreaks = "あ".repeat(66) + "\n" + "あ".repeat(66) + "\n" + "あ".repeat(66);
    String email254 = "a".repeat(254 - "@example.com".length()) + "@example.com";

    assertThat(check(RECIPIENT_PHONE, "03-1234-5678")).isEmpty();
    assertThat(check(RECIPIENT_PHONE, "090-1234-56789")).contains(badFormat(RECIPIENT_PHONE));
    assertThat(check(CUSTOMER_PHONE, "０３-１２３４-５６７８")).contains(badFormat(CUSTOMER_PHONE));
    assertThat(check(CUSTOMER_PHONE, "0-3-1-2-3-4-5-6-7-8")).isEmpty();
    assertThat(check(CUSTOMER_PHONE, "0-9-0-1-2-3-4-5-6-7-8")).contains(badFormat(CUSTOMER_PHONE));
    assertThat(check(RECIPIENT_NAME, "あ".repeat(50))).isEmpty();
    assertThat(check(RECIPIENT_NAME, "あ".repeat(51))).contains(tooLong(RECIPIENT_NAME, 50));
    assertThat(check(CUSTOMER_NAME, "\u3000\u00a0")).contains(required(CUSTOMER_NAME));
    assertThat(check(RECIPIENT_NAME, "見本\t一郎")).contains(badFormat(RECIPIENT_NAME));
    assertThat(check(MESSAGE, twoBreaks)).isEmpty();
    assertThat(check(CUSTOMER_EMAIL, email254)).isEmpty();
    assertThat(check(CUSTOMER_EMAIL, "mihon@@example.com")).contains(badFormat(CUSTOMER_EMAIL));
    assertThat(check(CUSTOMER_EMAIL, "")).isEmpty();
  }

  @Nested
  @DisplayName("誤りの並び")
  class ErrorOrder {

    private final DeliveryPeriod period = DeliveryPeriod.orderedOn(LocalDate.parse("2026-12-19"));

    @Test
    @DisplayName("見つかった欄の誤りを、届け日、届け先の名前、住所、電話番号、メッセージ、注文者の名前、電話番号、メールアドレスの順にすべて返す（BR23.5、CT4）")
    void returnsErrorsInScreenOrder() {
      OrderRequest request =
          OrderRequest.of(
              "b-1",
              "",
              new Recipient("あ".repeat(51), "架空県\t見本市", "03-1234-567"),
              "あ".repeat(201),
              new Customer("\u3000", "03-1234-5678", "mihon@@example.com"));

      assertThat(request.errors(period))
          .containsExactly(
              required("deliveryDate"),
              tooLong(RECIPIENT_NAME, 50),
              badFormat(RECIPIENT_ADDRESS),
              badFormat(RECIPIENT_PHONE),
              tooLong(MESSAGE, 200),
              required(CUSTOMER_NAME),
              badFormat(CUSTOMER_EMAIL));
    }

    @Test
    @DisplayName("届け日が範囲の外なら、届け日の誤りとして先頭に返す。確定のための確かめには、範囲の外を入れない（BR24.1、CT4）")
    void separatesDeliveryDateOutOfRange() {
      OrderRequest request =
          OrderRequest.of(
              "b-1",
              "2026-12-21",
              new Recipient("見本 一郎", "架空県見本市 1-2-3", "000-0000-0000"),
              "",
              new Customer("見本 花子", "090-0000-00001", ""));

      assertThat(request.errors(period))
          .containsExactly(FieldError.outOfRange("deliveryDate"), badFormat(CUSTOMER_PHONE));
      assertThat(request.inputErrors()).containsExactly(badFormat(CUSTOMER_PHONE));
    }
  }

  /** 届いた文字を整えてから確かめる。 */
  private static Optional<FieldError> check(String field, String sent) {
    return OrderInputRules.check(field, OrderText.normalize(sent));
  }
}
