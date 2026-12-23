package com.bouquet.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.inventory.screen.StockForm;
import com.bouquet.inventory.screen.StockInput;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import java.util.List;
import java.util.stream.IntStream;

/** 在庫の保存のテストで使う、入力と結果の書き方です。 */
final class StockScenes {

  /** 時計の「今日」（2026 年 12 月 21 日）です。単品の品質維持日数は 5 日です。 */
  static final String TODAY = "2026-12-21";

  private StockScenes() {}

  static StockInput.Lot lot(String arrivedOn, String quantity) {
    return new StockInput.Lot(arrivedOn, quantity);
  }

  /** 新しい入荷予定です。 */
  static StockInput.Arrival arrival(String arrivesOn, String quantity) {
    return new StockInput.Arrival("", arrivesOn, quantity, false);
  }

  /** すでにある入荷予定を、画面から送り直すときの行です。 */
  static StockInput.Arrival arrival(long arrivalId, String arrivesOn, String quantity) {
    return new StockInput.Arrival(String.valueOf(arrivalId), arrivesOn, quantity, false);
  }

  static StockInput.Arrival deleting(long arrivalId) {
    return new StockInput.Arrival(String.valueOf(arrivalId), "", "", true);
  }

  static StockInput input(int version, String countedOn, List<StockInput.Lot> lots) {
    return new StockInput(String.valueOf(version), countedOn, lots, List.of());
  }

  static StockInput input(
      int version, String countedOn, List<StockInput.Lot> lots, List<StockInput.Arrival> arrivals) {
    return new StockInput(String.valueOf(version), countedOn, lots, arrivals);
  }

  /** 数えた日が今日で、行が 1 つもない入力です。 */
  static StockInput empty(int version) {
    return input(version, TODAY, List.of());
  }

  /** 入荷日が異なる行を、指定した数だけ作ります。数量は 0 で、使える最後の日の検査を受けません。 */
  static List<StockInput.Lot> lots(int count) {
    return IntStream.range(0, count)
        .mapToObj(i -> lot(java.time.LocalDate.parse("2026-12-20").minusDays(i).toString(), "0"))
        .toList();
  }

  /** 日付の異なる新しい入荷予定を、指定した数だけ作ります（数量は 1）。 */
  static List<StockInput.Arrival> arrivals(int count) {
    return IntStream.range(0, count)
        .mapToObj(i -> arrival(java.time.LocalDate.parse(TODAY).plusDays(i).toString(), "1"))
        .toList();
  }

  static StockForm formOf(Result<StockForm> result) {
    assertThat(result).isInstanceOf(Result.Ok.class);
    return ((Result.Ok<StockForm>) result).value();
  }

  static List<FieldError> errorsOf(Result<?> result) {
    assertThat(result).isInstanceOf(Result.Refused.class);
    Result.Refused<?> refused = (Result.Refused<?>) result;
    assertThat(refused.reason()).isEqualTo(RefusalReason.INVALID_INPUT);
    return refused.errors();
  }

  static FieldError error(String field, Integer row, com.bouquet.shared.FieldReason reason) {
    return new FieldError(field, row, reason, null);
  }

  static FieldError error(
      String field, Integer row, com.bouquet.shared.FieldReason reason, String detail) {
    return new FieldError(field, row, reason, detail);
  }
}
