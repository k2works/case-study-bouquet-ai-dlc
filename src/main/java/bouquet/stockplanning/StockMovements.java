package bouquet.stockplanning;

import bouquet.catalog.Catalog;
import bouquet.catalog.CatalogKind;
import bouquet.catalog.Item;
import bouquet.catalog.LockedItem;
import bouquet.operationlog.NewEntry;
import bouquet.operationlog.OperationLog;
import bouquet.shared.Actor;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.Conflict;
import bouquet.shared.FieldErrors;
import bouquet.shared.Page;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.TimeOrderedIds;
import bouquet.shared.database.Transactions;
import bouquet.stockplanning.Correction.Reason;
import bouquet.stockplanning.StockChange.Kind;
import bouquet.stockplanning.StockLot.Origin;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

/**
 * 使い始めの在庫の登録、廃棄、在庫数の修正（K5、BR13 から BR15、BR20）。
 *
 * <p>3 つの操作は、入口の確かめ、取引、操作の記録を、{@link #record} で共通にする。入荷分の書き換えと増減の記録と操作の記録は、 1
 * つの取引の中で行い、どれかが失敗したら、全部を取り消す（NFR7.6）。同じ単品の操作は、単品の行を押さえて順番に行う（NFR7.7）。
 */
@Component
class StockMovements {
  /** 同じ送信の印が、すでに記録されている（NFR7.8）。details は、1 回目で記録した {@link Recorded}。 */
  static final String DUPLICATE_SUBMISSION = "duplicate-submission";

  private static final Logger LOG = LoggerFactory.getLogger(StockMovements.class);
  private static final String INITIAL = "stock.initial-registered";
  private static final String DISPOSED = "stock.disposed";
  private static final String CORRECTED = "stock.corrected";
  private static final String QUANTITY_MESSAGE = "本数は 1 以上を入れてください。";
  private static final int MAX_QUANTITY = 1_000_000;

  /** 送信の印の長さの上限。索引の大きさの上限を超えないようにする。 */
  static final int MAX_KEY_LENGTH = 100;

  private final StockStore store;
  private final Catalog catalog;
  private final Transactions transactions;
  private final BusinessCalendar calendar;
  private final TimeOrderedIds ids;
  private final Clock clock;
  private final OperationLog operationLog;

  StockMovements(
      StockStore store,
      Catalog catalog,
      Transactions transactions,
      BusinessCalendar calendar,
      TimeOrderedIds ids,
      Clock clock,
      OperationLog operationLog) {
    this.store = store;
    this.catalog = catalog;
    this.transactions = transactions;
    this.calendar = calendar;
    this.ids = ids;
    this.clock = clock;
    this.operationLog = operationLog;
  }

  // ---- 使い始めの在庫（BR13.1） ----

  Result<Recorded> registerInitialStock(Actor actor, InitialStock input) {
    return record(
        actor,
        INITIAL,
        input.submissionKey(),
        () -> {
          var today = calendar.today();
          var locked = catalog.lockItems(List.of(input.itemCode()));
          var errors = new FieldErrors();
          if (locked.isEmpty()) {
            errors.add("itemCode", "登録されている単品を選んでください。");
          }
          if (input.arrivalDate() == null || input.arrivalDate().isAfter(today)) {
            errors.add("arrivalDate", "入荷日は今日以前の日を入れてください。");
          }
          checkQuantity(errors, input.quantity());
          checkKey(errors, input.submissionKey());
          if (!errors.isEmpty()) {
            return errors.toResult();
          }
          var duplicate = duplicateOf(input.submissionKey());
          if (duplicate.isPresent()) {
            return duplicate.get();
          }
          var lot = newInitialLot(input, locked.getFirst());
          store.insertLot(lot);
          var change =
              change(
                  actor,
                  lot.lotId(),
                  Kind.INITIAL,
                  lot.receivedQuantity(),
                  0,
                  input.submissionKey());
          store.insertChange(change);
          catalog.markUsed(CatalogKind.ITEM, lot.itemCode());
          log(actor, INITIAL, lot, change, "使い始めの在庫");
          return Result.done(new Recorded(change, lot));
        });
  }

  private StockLot newInitialLot(InitialStock input, LockedItem item) {
    var arrival = input.arrivalDate();
    var quantity = input.quantity();
    if (arrival == null || quantity == null) {
      throw new IllegalStateException("確かめた後の値が空です。");
    }
    return new StockLot(
        ids.next(),
        input.itemCode(),
        arrival,
        arrival.plusDays(item.shelfLifeDays()),
        quantity,
        quantity,
        Origin.INITIAL,
        null,
        1);
  }

  // ---- 廃棄（BR14） ----

  Result<Recorded> disposeLot(Actor actor, Disposal input) {
    return record(
        actor,
        DISPOSED,
        input.submissionKey(),
        () -> {
          var errors = new FieldErrors();
          checkQuantity(errors, input.quantity());
          checkKey(errors, input.submissionKey());
          if (!errors.isEmpty()) {
            return errors.toResult();
          }
          return changeLot(
              actor,
              DISPOSED,
              input.lotId(),
              input.readVersion(),
              input.submissionKey(),
              lot -> {
                var quantity = input.quantity();
                if (quantity > lot.remainingQuantity()) {
                  var tooMany = new FieldErrors();
                  tooMany.add("quantity", "残りは %d 本です。".formatted(lot.remainingQuantity()));
                  return Optional.of(tooMany.<Recorded>toResult());
                }
                return Optional.empty();
              },
              lot -> new Plan(Kind.DISPOSED, -input.quantity(), "廃棄"));
        });
  }

  // ---- 在庫数の修正（BR15） ----

  Result<Recorded> correctLot(Actor actor, Correction input) {
    return record(
        actor,
        CORRECTED,
        input.submissionKey(),
        () -> {
          var errors = new FieldErrors();
          errors.requireRange("quantity", input.quantity(), 0, MAX_QUANTITY);
          if (input.reason() == null) {
            errors.add("reason", "理由を選んでください。");
          }
          checkKey(errors, input.submissionKey());
          if (!errors.isEmpty()) {
            return errors.toResult();
          }
          var quantity = input.quantity();
          var reason = input.reason();
          return changeLot(
              actor,
              CORRECTED,
              input.lotId(),
              input.readVersion(),
              input.submissionKey(),
              lot -> {
                var wrong = new FieldErrors();
                if (quantity == lot.remainingQuantity()) {
                  wrong.add("quantity", "本数が変わっていません。");
                } else if (reason == Reason.DAMAGED && quantity > lot.remainingQuantity()) {
                  wrong.add("quantity", "傷みで増やすことはできません。");
                }
                return wrong.isEmpty() ? Optional.empty() : Optional.of(wrong.<Recorded>toResult());
              },
              lot ->
                  reason == Reason.DAMAGED
                      ? new Plan(Kind.DAMAGED, quantity - lot.remainingQuantity(), "傷み")
                      : new Plan(Kind.MISCOUNTED, quantity - lot.remainingQuantity(), "数え違い"));
        });
  }

  // ---- 共通 ----

  /** 入荷分の増減の記録の元。 */
  private record Plan(Kind kind, int quantity, String reasonText) {}

  /**
   * 入荷分を読んで押さえ、版と送信の印を確かめ、残りの書き換えと増減と操作の記録を 1 つの取引の中で残す。
   *
   * @param check 入荷分を見て、断る理由があれば返す
   */
  private Result<Recorded> changeLot(
      Actor actor,
      String operation,
      String lotId,
      int readVersion,
      @Nullable String key,
      java.util.function.Function<StockLot, Optional<Result<Recorded>>> check,
      java.util.function.Function<StockLot, Plan> plan) {
    var found = store.findLot(lotId);
    if (found.isEmpty()) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    // 単品の行を、コードの順に押さえてから、入荷分を読み直す（K5）。
    catalog.lockItems(List.of(found.get().itemCode()));
    var duplicate = duplicateOf(key);
    if (duplicate.isPresent()) {
      return duplicate.get();
    }
    var lot = store.lockLot(lotId).orElseThrow();
    if (lot.version() != readVersion) {
      return changedByOther(lot);
    }
    var refusal = check.apply(lot);
    if (refusal.isPresent()) {
      return refusal.get();
    }
    var decided = plan.apply(lot);
    var after = lot.remainingQuantity() + decided.quantity();
    if (!store.updateLot(lotId, after, readVersion)) {
      return changedByOther(lot);
    }
    var change =
        change(actor, lotId, decided.kind(), decided.quantity(), lot.remainingQuantity(), key);
    store.insertChange(change);
    var saved = store.findLot(lotId).orElseThrow();
    log(actor, operation, saved, change, decided.reasonText());
    return Result.done(new Recorded(change, saved));
  }

  private Result<Recorded> changedByOther(StockLot lot) {
    var last = store.lastChangeOf(lot.lotId());
    return Result.refused(
        Refusal.CHANGED_BY_OTHER,
        new Conflict(
            last.map(StockChange::staffId).orElse(null),
            last.map(StockChange::recordedAt).orElse(null),
            lot));
  }

  private StockChange change(
      Actor actor,
      String lotId,
      Kind kind,
      int quantity,
      int before,
      @Nullable String submissionKey) {
    return new StockChange(
        ids.next(),
        lotId,
        kind,
        quantity,
        before,
        before + quantity,
        calendar.today(),
        actor.isStaff() ? actor.id() : null,
        clock.instant(),
        submissionKey);
  }

  private void log(Actor actor, String operation, StockLot lot, StockChange change, String reason) {
    operationLog.appendEntry(
        actor,
        NewEntry.of(
            operation,
            "stock-lot",
            lot.lotId(),
            "単品 %s、入荷分 %s、%d 本 → %d 本、%s"
                .formatted(
                    lot.itemCode(),
                    lot.lotId(),
                    change.quantityBefore(),
                    change.quantityAfter(),
                    reason)));
  }

  private static void checkKey(FieldErrors errors, @Nullable String key) {
    if (key != null && key.length() > MAX_KEY_LENGTH) {
      errors.add("key", "送信の印が長すぎます。画面を開き直してください。");
    }
  }

  private static void checkQuantity(FieldErrors errors, @Nullable Integer quantity) {
    if (quantity == null || quantity < 1) {
      errors.add("quantity", QUANTITY_MESSAGE);
    } else if (quantity > MAX_QUANTITY) {
      errors.add("quantity", "本数は 1,000,000 以下を入れてください。");
    }
  }

  /** 同じ印の増減がすでにあれば、1 回目の内容を添えて断る（NFR7.8）。 */
  private Optional<Result<Recorded>> duplicateOf(@Nullable String key) {
    if (key == null) {
      return Optional.empty();
    }
    return store
        .findChangeByKey(key)
        .map(first ->
            Result.refused(
                DUPLICATE_SUBMISSION,
                new Recorded(first, store.findLot(first.lotId()).orElseThrow())));
  }

  /**
   * 取引を行い、断ったことを動作の記録に出す。
   *
   * <p>同時に届いた 2 回目は、送信の印の一意の制約に当たり、取引ごと取り消される。そのときは、1 回目の内容を添えて断る。
   */
  private Result<Recorded> record(
      Actor actor, String operation, @Nullable String key, Supplier<Result<Recorded>> work) {
    Result<Recorded> result;
    try {
      result = transactions.runChangingStock(actor, work);
    } catch (DuplicateKeyException e) {
      result = duplicateOf(key).orElseThrow(() -> e);
    }
    if (!result.isDone()) {
      var reason = result.refusal().reason();
      var event =
          reason.equals(DUPLICATE_SUBMISSION) ? "stock.duplicate-submission" : "stock.rejected";
      LOG.atInfo()
          .addKeyValue("event", event)
          .addKeyValue("operation", operation)
          .addKeyValue("reason", reason)
          .log("在庫の操作を断りました。");
    }
    return result;
  }

  // ---- 期限が来た入荷分と入荷分の読み取り ----

  Page<ExpiredLot> listExpiredLots(int pageNumber) {
    return transactions.readAtOnePoint(() -> {
      var today = calendar.today();
      return Page.load(
          pageNumber,
          store.countExpiredLots(today),
          offset -> {
            var lots = store.readExpiredLots(today, Page.SIZE, offset);
            var codes = lots.stream().map(StockLot::itemCode).distinct().toList();
            var names =
                codes.isEmpty()
                    ? Map.<String, String>of()
                    : catalog.getItems(codes).stream()
                        .collect(Collectors.toMap(Item::itemCode, Item::name));
            return lots.stream()
                .map(lot ->
                    new ExpiredLot(
                        lot,
                        names.getOrDefault(lot.itemCode(), lot.itemCode()),
                        lot.expiryDate().isBefore(today)))
                .toList();
          });
    });
  }

  int countExpiredLots() {
    return store.countExpiredLots(calendar.today());
  }

  List<StockLot> listLots(String itemCode) {
    return store.readLotsOfItem(itemCode);
  }

  Optional<StockLot> findLot(String lotId) {
    return store.findLot(lotId);
  }

  /** 確かめるための日付。 */
  LocalDate today() {
    return calendar.today();
  }
}
