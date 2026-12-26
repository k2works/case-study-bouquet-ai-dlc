package bouquet.ordering.calculation;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 結束と出荷できずの決まり（BR40.3、BR40.5、BR42.1、BR42.3）。保存、画面、時計を知らない。今日は、日本時間の日付として引数で受ける。
 *
 * <p>状態と日付の条件は {@link OrderStates#canMove} と同じ答えになる。
 */
public final class BundlingRules {
  /**
   * 結束の 1 回の件数の上限。ここ 1 か所だけで持つ（NFR1.40）。規模のデータの測定（4 回、負荷の平均 8 から 18）で、取引の中の時間の 95% が 1.5
   * 秒以内に毎回収まった最大の件数。 50 件は 1.03 から 1.20 秒、60 件は 1.26 から 1.51 秒（1 回が超過）、100 件は 1.9 から 2.2 秒だった。
   */
  public static final int MAX_TARGETS = 50;

  public static final String DATE_PASSED = "date-passed";
  public static final String NOT_YET = "not-yet";
  public static final String TRANSITION_NOT_ALLOWED = "transition-not-allowed";

  /** 月ごとの件数に出せる範囲の上限（か月）。 */
  static final int MAX_MONTHS = 36;

  private static final int DEFAULT_MONTHS = 12;
  private static final Pattern MONTH = Pattern.compile("[0-9]{4}-[0-9]{2}");

  private BundlingRules() {}

  /** 出荷の 1 回の件数の上限。出荷の区切りの表示（100 件まで）と同じ。出荷は単品と在庫に触れず、取引が短い（NFR1.42）。 */
  public static final int MAX_SHIP_TARGETS = 100;

  /** 結束で選んだ受注の確かめ。問題がなければ null、あれば画面に示す文。 */
  public static @Nullable String checkTargets(List<String> orderNumbers) {
    return check(orderNumbers, MAX_TARGETS, "結束");
  }

  /** 出荷で選んだ受注の確かめ。問題がなければ null、あれば画面に示す文。 */
  public static @Nullable String checkShipTargets(List<String> orderNumbers) {
    return check(orderNumbers, MAX_SHIP_TARGETS, "出荷");
  }

  private static @Nullable String check(List<String> orderNumbers, int maximum, String action) {
    if (orderNumbers.isEmpty()) {
      return "受注を 1 件以上選んでください。";
    }
    if (orderNumbers.size() > maximum) {
      return "1 回に%sできるのは %d 件までです。続けて 2 回に分けてください。".formatted(action, maximum);
    }
    var seen = new HashSet<String>();
    for (var number : orderNumbers) {
      if (!OrderNumberForm.isValid(number)) {
        return "注文番号の形が正しくありません。";
      }
      if (!seen.add(number)) {
        return "同じ受注を重ねて選んでいます。";
      }
    }
    return null;
  }

  /** 結束できるか。受付済みで、出荷日が今日の受注だけ。 */
  public static BundleOutcome bundleOutcome(String status, LocalDate today, LocalDate shipDate) {
    if (!status.equals(OrderStates.ACCEPTED)) {
      return BundleOutcome.NOT_ACCEPTED;
    }
    if (shipDate.isBefore(today)) {
      return BundleOutcome.DATE_PASSED;
    }
    return shipDate.isAfter(today) ? BundleOutcome.NOT_YET : BundleOutcome.OK;
  }

  /** 出荷できずにできるか。受付済みで、出荷日が今日以前の受注だけ。 */
  public static BundleOutcome couldNotShipOutcome(
      String status, LocalDate today, LocalDate shipDate) {
    if (!status.equals(OrderStates.ACCEPTED)) {
      return BundleOutcome.NOT_ACCEPTED;
    }
    return today.isBefore(shipDate) ? BundleOutcome.NOT_YET : BundleOutcome.OK;
  }

  /** 結果に当たる断りの理由。してよいなら null。 */
  public static @Nullable String refusalOf(BundleOutcome outcome) {
    return switch (outcome) {
      case OK -> null;
      case NOT_ACCEPTED -> TRANSITION_NOT_ALLOWED;
      case DATE_PASSED -> DATE_PASSED;
      case NOT_YET -> NOT_YET;
    };
  }

  /** 月ごとの件数の始めの月の既定（今の月を含めて 12 か月）。 */
  public static YearMonth defaultFrom(LocalDate today) {
    return YearMonth.from(today).minusMonths(DEFAULT_MONTHS - 1L);
  }

  /** 月の範囲の確かめ。問題がなければ null、あれば画面に示す文。 */
  public static @Nullable String checkMonths(YearMonth from, YearMonth to, LocalDate today) {
    if (from.isAfter(to)) {
      return "月の始めは、終わりより前にしてください。";
    }
    if (to.isAfter(YearMonth.from(today))) {
      return "今の月より先の月は選べません。";
    }
    if (from.until(to, java.time.temporal.ChronoUnit.MONTHS) >= MAX_MONTHS) {
      return "月の範囲は %d か月までです。".formatted(MAX_MONTHS);
    }
    return null;
  }

  /** 「2026-04」の形の月。形が違う、月が 01 から 12 でないときは null。 */
  public static @Nullable YearMonth parseMonth(String text) {
    if (!MONTH.matcher(text).matches()) {
      return null;
    }
    try {
      return YearMonth.parse(text);
    } catch (DateTimeException e) {
      return null;
    }
  }
}
