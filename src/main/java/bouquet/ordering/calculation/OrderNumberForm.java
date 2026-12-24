package bouquet.ordering.calculation;

import java.util.regex.Pattern;

/** 注文番号の形（BR31.3）。「O」と 6 桁。保存を知らない。 */
public final class OrderNumberForm {
  private static final Pattern FORM = Pattern.compile("O[0-9]{6}");

  private OrderNumberForm() {}

  /** 連番から、注文番号を作る。1 から 999999 だけ。 */
  public static String format(long sequence) {
    if (sequence < 1 || sequence > OrderLimits.ORDER_NUMBER_MAX) {
      throw new IllegalArgumentException("注文番号にできない連番です: " + sequence);
    }
    return "O%06d".formatted(sequence);
  }

  /** 注文番号の形か。 */
  public static boolean isValid(String text) {
    return FORM.matcher(text).matches();
  }

  /** 警告を出す境目を超えた連番か。 */
  public static boolean isNearLimit(long sequence) {
    return sequence > OrderLimits.ORDER_NUMBER_WARNING;
  }
}
