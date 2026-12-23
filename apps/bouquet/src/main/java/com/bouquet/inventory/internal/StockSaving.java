package com.bouquet.inventory.internal;

import com.bouquet.accounts.parts.Operator;
import com.bouquet.catalog.parts.CatalogParts;
import com.bouquet.catalog.parts.UsablePeriod;
import com.bouquet.inventory.screen.StockForm;
import com.bouquet.inventory.screen.StockInput;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * 在庫と入荷予定の保存の順番です（BR26.4）。単品があること、版、入力の検査、書き込みの順に確かめます。
 *
 * <p>呼ぶ側の保存のまとまりの中で動かします。断りは、書き込みの前か、書き込みの結果の 0 行で決まり、どちらも何も残しません。
 */
@Component
class StockSaving {

  private final CatalogParts catalog;
  private final StockQueries queries;
  private final StockWrites writes;
  private final StockReads reads;

  StockSaving(CatalogParts catalog, StockQueries queries, StockWrites writes, StockReads reads) {
    this.catalog = catalog;
    this.queries = queries;
    this.writes = writes;
    this.reads = reads;
  }

  /**
   * 保存します。
   *
   * @param now 操作の初めに求めた今の日時。今日と保存の日時に、同じ値を使う
   */
  Result<Saved> save(Operator operator, long itemId, StockInput input, OffsetDateTime now) {
    LocalDate today = now.toLocalDate();
    return catalog
        .usableUntil(itemId, List.of())
        .then(none -> sameVersion(itemId, input.version()))
        .then(version ->
            StockInputCheck.check(input, today, queries.allArrivals(itemId), usableUntil(itemId))
                .then(checked -> write(operator, itemId, version, checked, now)));
  }

  /** 画面を開いたときの版が、今の版と同じときだけ先へ進みます。形が違う値も、今とは違うものとして扱います（BR26.2）。 */
  private Result<Integer> sameVersion(long itemId, String sent) {
    InputCheck check = new InputCheck();
    int version = check.integer("version", sent, 0, Integer.MAX_VALUE);
    return check.errorCount() == 0 && version == queries.version(itemId)
        ? Result.ok(version)
        : Result.refused(RefusalReason.ALREADY_UPDATED);
  }

  private Result<Saved> write(
      Operator operator, long itemId, int version, CheckedStock checked, OffsetDateTime now) {
    StockWrites.Stamp stamp =
        new StockWrites.Stamp(checked.countedOn(), now, operator.id(), operator.name());
    if (!writes.saveStock(itemId, version, stamp)) {
      return Result.refused(RefusalReason.ALREADY_UPDATED);
    }
    writes.replaceLots(itemId, checked.lots());
    writes.addArrivals(itemId, checked.arrivals().added());
    checked
        .arrivals()
        .changed()
        .forEach(c -> writes.changeArrival(itemId, c.arrivalId(), c.arrivesOn(), c.quantity()));
    writes.deleteArrivals(itemId, checked.arrivals().deleted());
    return reads.form(itemId, now.toLocalDate()).map(form -> new Saved(form, checked));
  }

  /** 入荷日から使える最後の日を、C3 で求めます。単品があることは、先に確かめています。 */
  private Function<List<LocalDate>, Map<LocalDate, LocalDate>> usableUntil(long itemId) {
    return dates ->
        switch (catalog.usableUntil(itemId, dates)) {
          case Result.Ok<List<UsablePeriod>>(List<UsablePeriod> periods) ->
              periods.stream()
                  .collect(
                      Collectors.toMap(
                          UsablePeriod::arrivedOn, UsablePeriod::usableUntil, (a, b) -> a));
          default -> throw new IllegalStateException("使える最後の日を求められませんでした");
        };
  }

  /** 保存した後の内容と、保存した内容です。 */
  record Saved(StockForm form, CheckedStock checked) {}
}
