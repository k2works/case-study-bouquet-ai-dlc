package bouquet.purchasing.calculation;

import java.util.OptionalInt;
import java.util.regex.Pattern;

/** 発注番号の形（BR21.6）。「P」と 6 桁の連番で、桁をそろえてあるので、文字の順と数の順が同じになる。 */
public final class PurchaseNumbers {
  private static final Pattern FORM =
      Pattern.compile(
          "^" + PurchaseLimits.NUMBER_PREFIX + "[0-9]{" + PurchaseLimits.NUMBER_DIGITS + "}$");

  private PurchaseNumbers() {}

  public static String format(int number) {
    return PurchaseLimits.NUMBER_PREFIX
        + String.format("%0" + PurchaseLimits.NUMBER_DIGITS + "d", number);
  }

  /** 最後に使った番号の次。上限に達していれば、ない。 */
  public static OptionalInt next(int last) {
    return last >= PurchaseLimits.MAX_NUMBER ? OptionalInt.empty() : OptionalInt.of(last + 1);
  }

  public static boolean isValid(String purchaseNumber) {
    return purchaseNumber != null && FORM.matcher(purchaseNumber).matches();
  }

  /** 番号の数の部分。形に合わなければ、ない。 */
  public static OptionalInt numberOf(String purchaseNumber) {
    return isValid(purchaseNumber)
        ? OptionalInt.of(
            Integer.parseInt(purchaseNumber.substring(PurchaseLimits.NUMBER_PREFIX.length())))
        : OptionalInt.empty();
  }
}
