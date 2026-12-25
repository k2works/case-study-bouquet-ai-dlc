package com.example.bouquet.ordering.domain;

import com.example.bouquet.shared.FieldError;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.regex.Pattern;

/** 注文の入力の決まり（BR23.1 から BR23.6、SD23）。受け取る側の確かめの正本で、画面に渡す決まり（CT4 の getInputRules）も、ここの値を写す。 */
public final class OrderInputRules {

  /** 電話番号の数字の数（BR23.2）。 */
  public static final List<Integer> PHONE_DIGITS = List.of(10, 11);

  /** 電話番号の、ハイフンを含めた全体の長さの上限。超えれば badFormat（BR23.2）。 */
  public static final int PHONE_MAX_LENGTH = 20;

  /** 見た目の 1 文字あたりの、符号の数の上限（BR23.1、Q10）。 */
  private static final int CODE_POINTS_PER_CHARACTER = 4;

  private static final int EMAIL_MAX_LENGTH = 254;

  private static final Pattern GRAPHEME = Pattern.compile("\\X");
  private static final Pattern CONTROL = Pattern.compile("[\\p{Cc}\\p{Zl}\\p{Zp}]");
  private static final Pattern CONTROL_BUT_LINE_FEED =
      Pattern.compile("[[\\p{Cc}\\p{Zl}\\p{Zp}]&&[^\\n]]");
  private static final Pattern PHONE = Pattern.compile("[0-9-]+");
  private static final Pattern EMAIL_SPACE =
      Pattern.compile("[\\p{IsWhite_Space}\\p{Cc}\\p{Zl}\\p{Zp}]");

  private static final List<Rule> RULES =
      List.of(
          new Rule(
              "deliveryDate", true, OptionalInt.empty(), OptionalInt.empty(), Format.NONE, false),
          text("recipient.name", true, 50, false),
          text("recipient.address", true, 200, true),
          phone("recipient.phone"),
          text("message", false, 200, true),
          text("customer.name", true, 50, false),
          phone("customer.phone"),
          new Rule(
              "customer.email",
              false,
              OptionalInt.of(EMAIL_MAX_LENGTH),
              OptionalInt.of(EMAIL_MAX_LENGTH * CODE_POINTS_PER_CHARACTER),
              Format.EMAIL,
              false));

  /** 形の名前。 */
  public enum Format {
    /** 形を見ない。 */
    NONE,
    /** 電話番号（BR23.2）。 */
    PHONE,
    /** メールアドレス（BR23.3）。 */
    EMAIL
  }

  /**
   * 1 つの欄の決まり。
   *
   * @param field 欄の名前
   * @param required 必ず入れる欄か
   * @param maxLength 見た目の文字数の上限
   * @param maxCodePoints 符号の数の上限
   * @param format 形の名前
   * @param multiline 改行（LF）を受け付けるか
   */
  public record Rule(
      String field,
      boolean required,
      OptionalInt maxLength,
      OptionalInt maxCodePoints,
      Format format,
      boolean multiline) {}

  private OrderInputRules() {}

  /** 欄ごとの決まりを、CT4 の欄の順に返す。 */
  public static List<Rule> rules() {
    return RULES;
  }

  /** 整えた値を確かめ、欄の誤りを 1 つだけ返す。required、tooLong、badFormat の順に見る（BR23.5）。 */
  public static Optional<FieldError> check(String field, String value) {
    Rule rule = ruleOf(field);
    if (value.isEmpty()) {
      return rule.required() ? Optional.of(FieldError.required(field)) : Optional.empty();
    }
    if (rule.format() == Format.PHONE) {
      return isPhone(value) ? Optional.empty() : Optional.of(FieldError.badFormat(field));
    }
    if (isTooLong(rule, value)) {
      return Optional.of(FieldError.tooLong(field, rule.maxLength().orElseThrow()));
    }
    return hasRightForm(rule, value) ? Optional.empty() : Optional.of(FieldError.badFormat(field));
  }

  private static Rule ruleOf(String field) {
    return RULES.stream()
        .filter(rule -> rule.field().equals(field))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("決まりのない欄です: " + field));
  }

  private static boolean isTooLong(Rule rule, String value) {
    long graphemes = GRAPHEME.matcher(value).results().count();
    int codePoints = value.codePointCount(0, value.length());
    return graphemes > rule.maxLength().orElse(Integer.MAX_VALUE)
        || codePoints > rule.maxCodePoints().orElse(Integer.MAX_VALUE);
  }

  private static boolean hasRightForm(Rule rule, String value) {
    if (rule.format() == Format.EMAIL) {
      return isEmail(value);
    }
    Pattern forbidden = rule.multiline() ? CONTROL_BUT_LINE_FEED : CONTROL;
    return !forbidden.matcher(value).find();
  }

  /** 半角の数字とハイフンだけで、数字が 10 個か 11 個、全体が 20 文字まで（BR23.2）。 */
  private static boolean isPhone(String value) {
    long digits = value.chars().filter(c -> c != '-').count();
    return value.length() <= PHONE_MAX_LENGTH
        && PHONE.matcher(value).matches()
        && PHONE_DIGITS.contains((int) digits);
  }

  /** 「@」を 1 つだけ含み、前と後が空でなく、空白と制御の文字を含まない（BR23.3）。 */
  private static boolean isEmail(String value) {
    int at = value.indexOf('@');
    return at > 0
        && at == value.lastIndexOf('@')
        && at < value.length() - 1
        && !EMAIL_SPACE.matcher(value).find();
  }

  private static Rule text(String field, boolean required, int maxLength, boolean multiline) {
    return new Rule(
        field,
        required,
        OptionalInt.of(maxLength),
        OptionalInt.of(maxLength * CODE_POINTS_PER_CHARACTER),
        Format.NONE,
        multiline);
  }

  private static Rule phone(String field) {
    return new Rule(
        field,
        true,
        OptionalInt.of(PHONE_MAX_LENGTH),
        OptionalInt.of(PHONE_MAX_LENGTH),
        Format.PHONE,
        false);
  }
}
