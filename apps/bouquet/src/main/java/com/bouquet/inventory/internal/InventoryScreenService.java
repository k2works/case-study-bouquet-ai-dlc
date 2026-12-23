package com.bouquet.inventory.internal;

import com.bouquet.accounts.parts.Operator;
import com.bouquet.accounts.parts.OperatorCheck;
import com.bouquet.accounts.parts.Requirement;
import com.bouquet.catalog.parts.CatalogParts;
import com.bouquet.inventory.screen.InventoryScreen;
import com.bouquet.inventory.screen.StockCount;
import com.bouquet.inventory.screen.StockForm;
import com.bouquet.inventory.screen.StockInput;
import com.bouquet.shared.Entrance;
import com.bouquet.shared.EventLog;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.JapanClock;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Service;

/** 数えた在庫と入荷予定を入れる決まりです（BR24〜BR27）。 */
@Service
class InventoryScreenService implements InventoryScreen {

  private static final String SAVE = "inventory.save";

  private final Entrance entrance;
  private final OperatorCheck operatorCheck;
  private final CatalogParts catalog;
  private final StockQueries queries;
  private final StockReads reads;
  private final StockSaving saving;
  private final JapanClock clock;

  InventoryScreenService(
      Entrance entrance,
      OperatorCheck operatorCheck,
      CatalogParts catalog,
      StockQueries queries,
      StockReads reads,
      StockSaving saving,
      JapanClock clock) {
    this.entrance = entrance;
    this.operatorCheck = operatorCheck;
    this.catalog = catalog;
    this.queries = queries;
    this.reads = reads;
    this.saving = saving;
    this.clock = clock;
  }

  @Override
  public Result<List<StockCount>> counts(SessionToken token) {
    return entrance.run(
        "inventory.counts",
        () -> purchaser(token),
        operator -> {
          LocalDate today = clock.now().toLocalDate();
          return Result.ok(
              queries.counts().stream()
                  .map(c -> new StockCount(c.itemId(), c.countedOn(), !c.countedOn().equals(today)))
                  .toList());
        });
  }

  @Override
  public Result<StockForm> stockForm(SessionToken token, String itemId) {
    return entrance.run(
        "inventory.stockForm",
        () -> purchaser(token),
        operator -> reads.form(idIn(itemId), clock.now().toLocalDate()));
  }

  @Override
  public Result<StockForm> save(SessionToken token, String itemId, StockInput input) {
    AtomicLong staffId = new AtomicLong();
    AtomicReference<CheckedStock> saved = new AtomicReference<>();
    long id = idIn(itemId);
    Result<StockForm> result =
        entrance.run(
            SAVE,
            () -> purchaser(token),
            operator -> {
              staffId.set(operator.id());
              return saving
                  .save(operator, id, input, clock.now())
                  .map(done -> {
                    saved.set(done.checked());
                    return done.form();
                  });
            });
    logOutcome(result, id, staffId.get(), saved.get());
    return result;
  }

  @Override
  public Result<LocalDate> usableUntil(SessionToken token, String itemId, String arrivedOn) {
    return entrance.run(
        "inventory.usableUntil",
        () -> purchaser(token),
        operator -> {
          long id = idIn(itemId);
          return catalog
              .usableUntil(id, List.of())
              .then(none -> dateOf(arrivedOn))
              .then(date ->
                  catalog
                      .usableUntil(id, List.of(date))
                      .map(periods -> periods.getFirst().usableUntil()));
        });
  }

  /** 保存できたことと、先に更新されていて断ったことを、別々の行で残します（NFR10.19、NFR10.20）。 */
  private static void logOutcome(
      Result<StockForm> result, long itemId, long staffId, CheckedStock saved) {
    if (result instanceof Result.Ok<StockForm> && saved != null) {
      EventLog.stockSaved(
          itemId,
          saved.countedOn(),
          saved.lots().size(),
          saved.lotQuantity(),
          saved.arrivals().added().size(),
          saved.arrivals().changed().size(),
          saved.arrivals().deleted().size(),
          staffId);
    } else if (result.refusedFor(RefusalReason.ALREADY_UPDATED)) {
      EventLog.stockConflicted(itemId, staffId);
    }
  }

  private Result<Operator> purchaser(SessionToken token) {
    return operatorCheck.check(token, Requirement.staff(Role.PURCHASER));
  }

  /** 送られた番号です。形が違えば、どの単品の番号でもない値になります。 */
  private static long idIn(String value) {
    return new InputCheck().id("itemId", value);
  }

  private static Result<LocalDate> dateOf(String text) {
    InputCheck check = new InputCheck();
    LocalDate date = check.date("arrivedOn", text);
    return check.resultOf(() -> date);
  }
}
