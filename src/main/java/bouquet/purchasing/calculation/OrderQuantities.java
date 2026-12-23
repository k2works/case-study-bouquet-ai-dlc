package bouquet.purchasing.calculation;

import java.util.ArrayList;
import java.util.List;

/** 発注する本数の切り上げと確かめ（BR21.1 から BR21.3、BR21.9）。保存、画面、時計を知らない。 */
public final class OrderQuantities {
  private static final String REQUIRED = "requiredQuantity";
  private static final String ORDERED = "orderedQuantity";

  private OrderQuantities() {}

  /** 必要な本数以上でいちばん小さい、購入単位数の倍数。 */
  public static int minimumOrder(int required, int purchaseUnit) {
    var units = (required + purchaseUnit - 1L) / purchaseUnit;
    return Math.toIntExact(units * purchaseUnit);
  }

  /** 切り上げても上限を超えない、必要な本数の最大。購入単位数が上限を超えるなら 0。 */
  public static int maximumRequired(int purchaseUnit) {
    return purchaseUnit > PurchaseLimits.MAX_QUANTITY
        ? 0
        : purchaseUnit * (PurchaseLimits.MAX_QUANTITY / purchaseUnit);
  }

  /** 人が発注する本数を入れなければ、最小の本数とする。 */
  public static int orderedOrMinimum(Integer ordered, int required, int purchaseUnit) {
    return ordered == null ? minimumOrder(required, purchaseUnit) : ordered;
  }

  /**
   * 必要な本数と発注する本数を確かめる。
   *
   * @param required 整数として読めなければ null
   * @param ordered 入れなければ null（最小の本数とする）
   */
  public static List<Problem> check(Integer required, Integer ordered, int purchaseUnit) {
    var problems = new ArrayList<Problem>();
    if (required == null || required < 1) {
      problems.add(new Problem(REQUIRED, "必要な本数は 1 以上の整数を入れてください。"));
      return problems;
    }
    var maximum = maximumRequired(purchaseUnit);
    if (maximum == 0) {
      problems.add(new Problem(REQUIRED, "購入単位数が大きすぎます。"));
      return problems;
    }
    if (required > maximum) {
      problems.add(
          new Problem(REQUIRED, "必要な本数は %d 本までです（購入単位数 %d）。".formatted(maximum, purchaseUnit)));
      return problems;
    }
    if (ordered != null) {
      checkOrdered(problems, ordered, minimumOrder(required, purchaseUnit), purchaseUnit);
    }
    return problems;
  }

  private static void checkOrdered(
      List<Problem> problems, int ordered, int minimum, int purchaseUnit) {
    if (ordered < 1) {
      problems.add(new Problem(ORDERED, "発注する本数は 1 以上の整数を入れてください。"));
    } else if (ordered > PurchaseLimits.MAX_QUANTITY) {
      problems.add(
          new Problem(ORDERED, "発注する本数は %d 本までです。".formatted(PurchaseLimits.MAX_QUANTITY)));
    } else if (ordered % purchaseUnit != 0) {
      problems.add(new Problem(ORDERED, "発注する本数は %d の倍数にしてください。".formatted(purchaseUnit)));
    } else if (ordered < minimum) {
      problems.add(new Problem(ORDERED, "必要な本数に足りません。最小は %d 本です。".formatted(minimum)));
    }
  }
}
