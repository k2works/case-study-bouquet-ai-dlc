package com.bouquet.shared;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * 入力を調べ、見つかった誤りをすべて集めます（BR1.1）。
 *
 * <p>誤りがあるときに返る値に意味はありません。最後に {@link #resultOf} で、誤りがなければ値を、あれば断りを返します。
 */
public final class InputCheck {

  /** 番号がないことを表します。本物の番号は 1 から始まります。 */
  public static final long NO_ID = 0;

  private static final Pattern ID = Pattern.compile("[1-9][0-9]{0,17}");
  private static final Pattern INTEGER = Pattern.compile("-?[0-9]+");
  private static final Pattern DATE = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}");

  /** これより桁が多い整数は、どの上限も超えています。 */
  private static final int MAX_DIGITS = 9;

  private final List<FieldError> errors;
  private final Integer row;

  public InputCheck() {
    this(new ArrayList<>(), null);
  }

  private InputCheck(List<FieldError> errors, Integer row) {
    this.errors = errors;
    this.row = row;
  }

  /** 繰り返しの行の中の項目を調べます。誤りには行の番号（0 から）が付きます。 */
  public InputCheck inRow(int rowNumber) {
    return new InputCheck(errors, rowNumber);
  }

  /** 必須の 1 行の文章。前後の空白を除いて返します。 */
  public String text(String field, String value, int maxLength) {
    String stripped = strip(value);
    if (stripped.isEmpty()) {
      reject(field, FieldReason.EMPTY);
    } else if (hasBrokenCharacter(stripped)) {
      reject(field, FieldReason.FORMAT);
    } else {
      checkLength(field, stripped, maxLength);
    }
    return stripped;
  }

  /** 省ける、複数行の文章。改行をそろえ、前後の空白を除いて返します。空なら null です。 */
  public String optionalLongText(String field, String value, int maxLength) {
    String stripped = strip(value).replace("\r\n", "\n").replace('\r', '\n');
    if (stripped.isEmpty()) {
      return null;
    }
    if (hasBrokenCharacter(stripped.replace("\n", "").replace("\t", ""))) {
      reject(field, FieldReason.FORMAT);
    } else {
      checkLength(field, stripped, maxLength);
    }
    return stripped;
  }

  /** 必須の整数。上限を超えた誤りには、上限の値が付きます。 */
  public int integer(String field, String value, int min, int max) {
    String stripped = strip(value);
    if (stripped.isEmpty()) {
      reject(field, FieldReason.EMPTY);
      return min;
    }
    if (!INTEGER.matcher(stripped).matches()) {
      reject(field, FieldReason.FORMAT);
      return min;
    }
    String digits = stripped.replaceFirst("^(-?)0+(?=[0-9])", "$1");
    boolean tooManyDigits = digits.length() > MAX_DIGITS;
    int number = tooManyDigits ? min : Integer.parseInt(digits);
    if (number > max || (tooManyDigits && !digits.startsWith("-"))) {
      reject(field, FieldReason.OUT_OF_RANGE, String.valueOf(max));
    } else if (number < min || tooManyDigits) {
      reject(field, FieldReason.OUT_OF_RANGE);
    }
    return number;
  }

  /** 必須の、単品や花束の番号。誤りがあれば {@link #NO_ID} を返します。 */
  public long id(String field, String value) {
    String stripped = strip(value);
    if (stripped.isEmpty()) {
      reject(field, FieldReason.EMPTY);
      return NO_ID;
    }
    if (!ID.matcher(stripped).matches()) {
      reject(field, FieldReason.FORMAT);
      return NO_ID;
    }
    return Long.parseLong(stripped);
  }

  /** 必須の日付。西暦 4 桁の YYYY-MM-DD だけを受け取ります。 */
  public LocalDate date(String field, String value) {
    String stripped = strip(value);
    if (stripped.isEmpty()) {
      reject(field, FieldReason.EMPTY);
      return LocalDate.EPOCH;
    }
    if (!DATE.matcher(stripped).matches() || stripped.startsWith("0000")) {
      reject(field, FieldReason.FORMAT);
      return LocalDate.EPOCH;
    }
    try {
      return LocalDate.parse(stripped);
    } catch (DateTimeException e) {
      // 2 月 30 日のように、形は合っていても日付でないもの
      reject(field, FieldReason.FORMAT);
      return LocalDate.EPOCH;
    }
  }

  public void reject(String field, FieldReason reason) {
    reject(field, reason, null);
  }

  public void reject(String field, FieldReason reason, String detail) {
    errors.add(new FieldError(field, row, reason, detail));
  }

  public List<FieldError> errors() {
    return List.copyOf(errors);
  }

  /** ここまでに見つかった誤りの数です。ある項目を調べて誤りが増えたかを、一覧を写さずに知るために使います。 */
  public int errorCount() {
    return errors.size();
  }

  /** 誤りがなければ値を作って返し、あれば、見つかった誤りをすべて付けて断ります。 */
  public <T> Result<T> resultOf(Supplier<T> value) {
    return errors.isEmpty() ? Result.ok(value.get()) : Result.invalid(errors);
  }

  /** 見た目の 1 文字に近い単位（コードポイント）で数えます。 */
  public static int lengthOf(String value) {
    return value.codePointCount(0, value.length());
  }

  /** 保存できない文字（制御文字と、組になっていないサロゲート）があるかを調べます。 */
  public static boolean hasBrokenCharacter(String value) {
    return value
        .codePoints()
        .anyMatch(character ->
            Character.isISOControl(character)
                || Character.getType(character) == Character.SURROGATE);
  }

  /** 前後の空白を除きます。全角の空白と、改行しない空白も含みます。null は空として扱います。 */
  public static String strip(String value) {
    if (value == null) {
      return "";
    }
    int start = 0;
    int end = value.length();
    while (start < end && isSpace(value.charAt(start))) {
      start++;
    }
    while (end > start && isSpace(value.charAt(end - 1))) {
      end--;
    }
    return value.substring(start, end);
  }

  private static boolean isSpace(char character) {
    return Character.isWhitespace(character) || Character.isSpaceChar(character);
  }

  private void checkLength(String field, String value, int maxLength) {
    int length = lengthOf(value);
    if (length > maxLength) {
      reject(field, FieldReason.TOO_LONG, String.valueOf(length));
    }
  }
}
