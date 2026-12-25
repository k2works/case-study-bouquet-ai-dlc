package com.bouquet.staffconsole;

import com.bouquet.shared.FieldError;
import com.bouquet.shared.Limits;
import com.bouquet.web.DisplayText;
import com.bouquet.web.FieldTexts;
import java.time.LocalDate;
import java.util.stream.Stream;

/** 電話注文の画面（S-12）の欄です。欄と理由から、誤りの文章を作ります（interaction-spec.md の「入力の誤りの文章」）。 */
enum PhoneField {
  ORDERER_NAME("orderer.name", "注文した人のお名前", Limits.NAME_LENGTH),
  ORDERER_PHONE("orderer.phone", "注文した人の電話番号", Limits.PHONE_LENGTH),
  BOUQUET("bouquetId", "花束", 0),
  DELIVERY_DATE("deliveryDate", "届け日", 0),
  RECIPIENT_NAME("recipientName", "届け先のお名前", Limits.NAME_LENGTH),
  RECIPIENT_ADDRESS("recipientAddress", "届け先の住所", Limits.ADDRESS_LENGTH),
  RECIPIENT_PHONE("recipientPhone", "届け先の電話番号", Limits.PHONE_LENGTH),
  MESSAGE("message", "お届けメッセージ", Limits.MESSAGE_LENGTH),
  SUBMISSION_KEY("submissionKey", "確定用の番号", 0);

  /** 画面の上からの欄の並びと、文章です。 */
  static final FieldTexts TEXTS =
      new FieldTexts(
          Stream.of(values()).map(field -> field.field).toList(),
          error ->
              Stream.of(values())
                  .filter(field -> field.field.equals(error.field()))
                  .findFirst()
                  .orElseThrow(() -> new IllegalArgumentException("知らない欄です：" + error.field()))
                  .messageOf(error));

  private static final DisplayText DATES = new DisplayText();

  private final String field;
  private final String label;
  private final int limit;

  PhoneField(String field, String label, int limit) {
    this.field = field;
    this.label = label;
    this.limit = limit;
  }

  private String messageOf(FieldError error) {
    return switch (error.reason()) {
      case EMPTY -> label + "を入力してください。";
      case TOO_EARLY -> "この花束を届けられる最短の日は " + date(error) + "です。";
      case TOO_LATE -> "届け日は " + date(error) + "までで選んでください。";
      case NO_WINDOW -> "この花束は、今は届け日を選べません。花材の入荷を待つか、別の花束を選んでください。";
      case TOO_LONG ->
          limit + " 文字以内で入力してください。" + (this == MESSAGE ? "今は " + error.detail() + " 文字です。" : "");
      case FORMAT, OUT_OF_RANGE, TOO_SHORT, DUPLICATE -> formatMessage();
    };
  }

  private static String date(FieldError error) {
    return DATES.staffDate(LocalDate.parse(error.detail()));
  }

  private String formatMessage() {
    return switch (this) {
      case BOUQUET -> "花束を選び直してください。";
      case DELIVERY_DATE -> "届け日を日付で入力してください。例：2026-12-25";
      case SUBMISSION_KEY -> "この画面を開き直してください。";
      default -> "使えない文字が入っています。入力し直してください。";
    };
  }
}
