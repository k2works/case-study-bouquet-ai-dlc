package bouquet.purchasing;

import bouquet.catalog.Catalog;
import bouquet.catalog.CatalogKind;
import bouquet.catalog.Item;
import bouquet.operationlog.NewEntry;
import bouquet.operationlog.OperationLog;
import bouquet.purchasing.calculation.ArrivalDates;
import bouquet.purchasing.calculation.Differences;
import bouquet.purchasing.calculation.OrderQuantities;
import bouquet.purchasing.calculation.Problem;
import bouquet.purchasing.calculation.PurchaseLimits;
import bouquet.purchasing.calculation.PurchaseNumbers;
import bouquet.purchasing.calculation.ShortageGap;
import bouquet.purchasing.calculation.ShortageQuery;
import bouquet.shared.Actor;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.Conflict;
import bouquet.shared.FieldErrors;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.database.BusyException;
import bouquet.shared.database.Transactions;
import bouquet.stockplanning.NewLot;
import bouquet.stockplanning.Outcome;
import bouquet.stockplanning.PlanChange;
import bouquet.stockplanning.PlannedArrival;
import bouquet.stockplanning.StockLot;
import bouquet.stockplanning.StockPlanning;
import bouquet.stockplanning.calculation.Shortage;
import bouquet.stockplanning.calculation.Wasted;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.CannotCreateTransactionException;

/**
 * 発注と入荷（Unit ④）。発注の記録、取り消し、入荷、入荷予定日の変更の 4 つの書き込みは、どれも同じ形で動く。
 *
 * <p>4 つは {@link Transactions#runChangingStock} で始め、単品の行を最初に押さえ、次に発注の行を押さえる（BR27.2）。 在庫と予定を変える K5
 * の呼び出しと、発注の保存と、操作の記録は、1 つの取引で確定し、どれかが失敗したら全部戻る（BR27.4）。
 */
@Component
public class Purchasing {
  /** 同じ送信ごとの番号の操作がすでにある。details は、1 回目の {@link PurchaseOrder} か {@link Receipt}。 */
  public static final String DUPLICATE_SUBMISSION = "duplicate-submission";

  /** 同時の操作を待ちきれなかった。details は原因（gate、lock、deadlock、connection）。何も変わっていない。 */
  public static final String LOCK_TIMEOUT = "lock-timeout";

  private static final Logger LOG = LoggerFactory.getLogger(Purchasing.class);
  private static final Duration FORECAST_LIMIT = Duration.ofMillis(1_500);
  private static final String PREVIEW_NUMBER = "PREVIEW";

  private final PurchaseStore store;
  private final Catalog catalog;
  private final StockPlanning planning;
  private final Transactions transactions;
  private final BusinessCalendar calendar;
  private final Clock clock;
  private final OperationLog operationLog;

  Purchasing(
      PurchaseStore store,
      Catalog catalog,
      StockPlanning planning,
      Transactions transactions,
      BusinessCalendar calendar,
      Clock clock,
      OperationLog operationLog) {
    this.store = store;
    this.catalog = catalog;
    this.planning = planning;
    this.transactions = transactions;
    this.calendar = calendar;
    this.clock = clock;
    this.operationLog = operationLog;
  }

  // ---- 発注の記録（BR21、BR22.1、BR22.4）----

  /** 発注を記録する。同じ番号の送信は、1 回目の内容を添えて断る（BR21.10）。 */
  public Result<PurchaseOrder> record(Actor actor, NewPurchase input) {
    var key = normalize(input.submissionKey());
    var keyError = checkKey(input.submissionKey());
    if (keyError != null) {
      return keyError.toResult();
    }
    var duplicate = duplicateOrder(key, input);
    if (duplicate.isPresent()) {
      return reported("record", duplicate.get());
    }
    Result<PurchaseOrder> result;
    try {
      result = execute(actor, "record", stage -> recordInTransaction(actor, input, key, stage));
    } catch (DuplicateKeyException e) {
      result = duplicateOrder(key, input).orElseThrow(() -> e);
    }
    return reported("record", result);
  }

  private Result<PurchaseOrder> recordInTransaction(
      Actor actor, NewPurchase input, @Nullable String key, Stage stage) {
    var today = calendar.today();
    var itemCode = input.itemCode() == null ? "" : input.itemCode();
    stage.is("lock-item");
    var locked = catalog.lockItems(List.of(itemCode));
    var errors = new FieldErrors();
    if (locked.isEmpty()) {
      errors.add("itemCode", "登録されている単品を選んでください。");
      checkDate(errors, input.expectedArrivalDate());
      return errors.toResult();
    }
    var item = catalog.getItems(List.of(itemCode)).getFirst();
    addProblems(
        errors,
        OrderQuantities.check(
            input.requiredQuantity(), input.orderedQuantity(), item.purchaseUnit()));
    if (input.expectedArrivalDate() == null) {
      checkDate(errors, null);
    } else {
      addProblems(
          errors,
          ArrivalDates.checkExpected(input.expectedArrivalDate(), today, item.leadTimeDays()));
    }
    if (!errors.isEmpty()) {
      return errors.toResult();
    }
    var required = input.requiredQuantity();
    var expected = input.expectedArrivalDate();
    if (required == null || expected == null) {
      throw new IllegalStateException("確かめた後の値が空です。");
    }
    var ordered =
        OrderQuantities.orderedOrMinimum(input.orderedQuantity(), required, item.purchaseUnit());
    stage.is("check-stopped");
    if (!item.isActive() && hasNoShortage(itemCode, today)) {
      errors.add("itemCode", "この単品は停止中で、不足もないため、発注できません。");
      return errors.toResult();
    }
    stage.is("mark-used");
    catalog.markUsed(CatalogKind.ITEM, itemCode);
    catalog.markUsed(CatalogKind.SUPPLIER, item.supplierId());
    stage.is("number");
    var next = store.nextNumber();
    if (next > PurchaseLimits.MAX_NUMBER) {
      errors.add("purchaseNumber", "発注番号が上限に達しました。");
      return errors.toResult();
    }
    var number = PurchaseNumbers.format(next);
    stage.is("insert-order");
    store.insert(
        new PurchaseOrder(
            number,
            itemCode,
            item.supplierId(),
            item.supplierName(),
            item.supplierContact(),
            item.purchaseUnit(),
            required,
            ordered,
            today,
            expected,
            "pending",
            null,
            null,
            null,
            key,
            null,
            1,
            actor.id(),
            actor.id(),
            clock.instant()));
    stage.is("put-arrival");
    var arrival =
        planning.putPlannedArrival(new PlannedArrival(number, itemCode, expected, ordered));
    if (!arrival.isDone()) {
      return Result.refused(arrival.refusal().reason(), arrival.refusal().details());
    }
    stage.is("log");
    operationLog.appendEntry(
        actor,
        NewEntry.of(
            "purchase.recorded",
            "purchase",
            number,
            "発注 %s、単品 %s、必要 %d 本、発注 %d 本、入荷予定日 %s"
                .formatted(number, itemCode, required, ordered, expected)));
    return Result.done(store.find(number).orElseThrow());
  }

  private boolean hasNoShortage(String itemCode, LocalDate today) {
    return planning
        .listShortages(List.of(itemCode), today, PurchaseLimits.ARRIVAL_DAYS)
        .value()
        .isEmpty();
  }

  private Optional<Result<PurchaseOrder>> duplicateOrder(@Nullable String key, NewPurchase input) {
    if (key == null) {
      return Optional.empty();
    }
    return store
        .findBySubmissionKey(key)
        .map(first ->
            sameContent(first, input)
                ? Result.<PurchaseOrder>refused(DUPLICATE_SUBMISSION, first)
                : differentContent());
  }

  private static boolean sameContent(PurchaseOrder first, NewPurchase input) {
    return first.itemCode().equals(input.itemCode())
        && java.util.Objects.equals(first.requiredQuantity(), input.requiredQuantity())
        && first.expectedArrivalDate().equals(input.expectedArrivalDate())
        && (input.orderedQuantity() == null || first.orderedQuantity() == input.orderedQuantity());
  }

  private static Result<PurchaseOrder> differentContent() {
    var errors = new FieldErrors();
    errors.add("submissionKey", "この送信の番号は、別の内容に使われています。画面を開き直してください。");
    return errors.toResult();
  }

  // ---- 取り消し（BR23.4、BR23.5）----

  public Result<PurchaseOrder> cancel(Actor actor, String purchaseNumber, int version) {
    var known = store.find(purchaseNumber);
    if (known.isEmpty()) {
      return reported("cancel", Result.refused(Refusal.NOT_FOUND));
    }
    return reported(
        "cancel",
        execute(
            actor,
            "cancel",
            stage -> {
              var order = lockOrder(known.get().itemCode(), purchaseNumber, stage);
              if (order.isEmpty()) {
                return Result.refused(Refusal.NOT_FOUND);
              }
              var stateError = checkOpen(order.get(), "取り消せません。");
              if (stateError != null) {
                return stateError.toResult();
              }
              if (order.get().version() != version) {
                return changedByOther(order.get());
              }
              stage.is("update-order");
              store.cancel(purchaseNumber, version, actor.id(), clock.instant());
              stage.is("remove-arrival");
              planning.removePlannedArrival(purchaseNumber);
              stage.is("log");
              operationLog.appendEntry(
                  actor,
                  NewEntry.of(
                      "purchase.cancelled",
                      "purchase",
                      purchaseNumber,
                      "発注 %s、単品 %s、発注 %d 本を取り消し"
                          .formatted(
                              purchaseNumber,
                              order.get().itemCode(),
                              order.get().orderedQuantity())));
              return Result.done(store.find(purchaseNumber).orElseThrow());
            }));
  }

  // ---- 入荷予定日の変更（BR25）----

  public Result<PurchaseOrder> changeArrival(Actor actor, ArrivalChange change) {
    var known = store.find(change.purchaseNumber());
    if (known.isEmpty()) {
      return reported("change", Result.refused(Refusal.NOT_FOUND));
    }
    return reported(
        "change",
        execute(
            actor,
            "change",
            stage -> {
              var order = lockOrder(known.get().itemCode(), change.purchaseNumber(), stage);
              if (order.isEmpty()) {
                return Result.refused(Refusal.NOT_FOUND);
              }
              var stateError = checkOpen(order.get(), "入荷予定日を変えられません。");
              if (stateError != null) {
                return stateError.toResult();
              }
              if (order.get().version() != change.version()) {
                return changedByOther(order.get());
              }
              var today = calendar.today();
              var item = catalog.getItems(List.of(order.get().itemCode())).getFirst();
              var errors = new FieldErrors();
              var isOverdue = order.get().expectedArrivalDate().isBefore(today);
              if (change.expectedArrivalDate() == null) {
                checkDate(errors, null);
              } else {
                addProblems(
                    errors,
                    ArrivalDates.checkChange(
                        change.expectedArrivalDate(), today, item.leadTimeDays(), isOverdue));
              }
              if (!errors.isEmpty()) {
                return errors.toResult();
              }
              var expected = change.expectedArrivalDate();
              stage.is("update-order");
              store.changeArrival(
                  change.purchaseNumber(), change.version(), expected, actor.id(), clock.instant());
              stage.is("put-arrival");
              planning.putPlannedArrival(
                  new PlannedArrival(
                      change.purchaseNumber(),
                      order.get().itemCode(),
                      expected,
                      order.get().orderedQuantity()));
              stage.is("log");
              operationLog.appendEntry(
                  actor,
                  NewEntry.of(
                      "purchase.arrival-changed",
                      "purchase",
                      change.purchaseNumber(),
                      "発注 %s、入荷予定日 %s から %s"
                          .formatted(
                              change.purchaseNumber(),
                              order.get().expectedArrivalDate(),
                              expected)));
              return Result.done(store.find(change.purchaseNumber()).orElseThrow());
            }));
  }

  // ---- 入荷（BR24）----

  public Result<Receipt> receive(Actor actor, NewReceipt input) {
    var key = normalize(input.submissionKey());
    var keyError = checkKey(input.submissionKey());
    if (keyError != null) {
      return keyError.toResult();
    }
    var known = store.find(input.purchaseNumber());
    if (known.isEmpty()) {
      return reported("receive", Result.refused(Refusal.NOT_FOUND));
    }
    var duplicate = duplicateReceipt(key, input.purchaseNumber());
    if (duplicate.isPresent()) {
      return reported("receive", duplicate.get());
    }
    Result<Receipt> result;
    try {
      result =
          execute(
              actor,
              "receive",
              stage -> receiveInTransaction(actor, input, key, known.get().itemCode(), stage));
    } catch (DuplicateKeyException e) {
      result = duplicateReceipt(key, input.purchaseNumber()).orElseThrow(() -> e);
    }
    return reported("receive", result);
  }

  private Result<Receipt> receiveInTransaction(
      Actor actor, NewReceipt input, @Nullable String key, String itemCode, Stage stage) {
    var order = lockOrder(itemCode, input.purchaseNumber(), stage);
    if (order.isEmpty()) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    var current = order.get();
    if (current.status().equals("received")) {
      if (key != null && key.equals(current.receiveSubmissionKey())) {
        return Result.refused(DUPLICATE_SUBMISSION, receiptOf(current));
      }
      return single("入荷済みの発注です。");
    }
    if (current.status().equals("cancelled")) {
      return single("取り消し済みの発注です。");
    }
    if (current.version() != input.version()) {
      return changedByOther(current);
    }
    var today = calendar.today();
    var errors = new FieldErrors();
    if (input.receivedDate() == null) {
      errors.add("receivedDate", "入荷した日を入れてください。");
    } else {
      addProblems(
          errors, ArrivalDates.checkReceived(input.receivedDate(), current.orderedDate(), today));
    }
    addProblems(errors, ArrivalDates.checkReceivedQuantity(input.receivedQuantity()));
    if (!errors.isEmpty()) {
      return errors.toResult();
    }
    var receivedDate = input.receivedDate();
    var quantity = input.receivedQuantity();
    if (receivedDate == null || quantity == null) {
      throw new IllegalStateException("確かめた後の値が空です。");
    }
    stage.is("receive-lot");
    var lot =
        planning.receiveLot(
            actor,
            new NewLot(
                itemCode,
                receivedDate,
                quantity,
                StockLot.Origin.PURCHASE,
                input.purchaseNumber()));
    if (!lot.isDone()) {
      return Result.refused(lot.refusal().reason(), lot.refusal().details());
    }
    stage.is("update-order");
    var changed =
        store.receive(
            input.purchaseNumber(),
            input.version(),
            receivedDate,
            quantity,
            lot.value().lotId(),
            key,
            actor.id(),
            clock.instant());
    if (changed != 1) {
      throw new IllegalStateException("押さえた発注の更新が行われませんでした: " + input.purchaseNumber());
    }
    stage.is("remove-arrival");
    planning.removePlannedArrival(input.purchaseNumber());
    stage.is("log");
    operationLog.appendEntry(
        actor,
        NewEntry.of(
            "purchase.received",
            "purchase",
            input.purchaseNumber(),
            "発注 %s、単品 %s、入荷した日 %s、%d 本（発注 %d 本）"
                .formatted(
                    input.purchaseNumber(),
                    itemCode,
                    receivedDate,
                    quantity,
                    current.orderedQuantity())));
    return Result.done(receiptOf(store.find(input.purchaseNumber()).orElseThrow()));
  }

  private Receipt receiptOf(PurchaseOrder order) {
    var lotId = order.lotId();
    var received = order.receivedQuantity();
    if (lotId == null || received == null) {
      throw new IllegalStateException("入荷済みの発注に入荷分がありません: " + order.purchaseNumber());
    }
    var difference = Differences.receiptText(received, order.orderedQuantity());
    return new Receipt(
        order,
        planning.findLot(lotId).orElseThrow(),
        received == order.orderedQuantity() ? "" : difference);
  }

  private Optional<Result<Receipt>> duplicateReceipt(@Nullable String key, String purchaseNumber) {
    if (key == null) {
      return Optional.empty();
    }
    return store
        .findByReceiveSubmissionKey(key)
        .map(first ->
            first.purchaseNumber().equals(purchaseNumber)
                ? Result.<Receipt>refused(DUPLICATE_SUBMISSION, receiptOf(first))
                : single("この送信の番号は、別の発注に使われています。"));
  }

  /** 記録した直後に期限切れになる入荷日か（BR24.7）。記録の前の案内のために使う。 */
  public boolean isExpiredOnArrival(String itemCode, LocalDate receivedDate) {
    return catalog.getItems(List.of(itemCode)).stream()
        .findFirst()
        .map(item ->
            Differences.isExpiredOnArrival(receivedDate, item.shelfLifeDays(), calendar.today()))
        .orElse(false);
  }

  // ---- 共通の処理 ----

  /** 4 つの書き込みが共通で行う、単品の行、次に発注の行を押さえる。 */
  private Optional<PurchaseOrder> lockOrder(String itemCode, String purchaseNumber, Stage stage) {
    stage.is("lock-item");
    catalog.lockItems(List.of(itemCode));
    stage.is("lock-order");
    return store.findForUpdate(purchaseNumber);
  }

  @Nullable
  private static FieldErrors checkOpen(PurchaseOrder order, String suffix) {
    var errors = new FieldErrors();
    switch (order.status()) {
      case "received" -> errors.add("purchaseNumber", "入荷済みの発注は" + suffix);
      case "cancelled" -> errors.add("purchaseNumber", "取り消し済みの発注は" + suffix);
      default -> {
        return null;
      }
    }
    return errors;
  }

  private static <T> Result<T> changedByOther(PurchaseOrder order) {
    return Result.refused(
        Refusal.CHANGED_BY_OTHER, new Conflict(order.updatedBy(), order.updatedAt(), order));
  }

  private static <T> Result<T> single(String message) {
    var errors = new FieldErrors();
    errors.add("purchaseNumber", message);
    return errors.toResult();
  }

  private static @Nullable String normalize(@Nullable String key) {
    return key == null || key.isEmpty() ? null : key;
  }

  /** 空文字と、長すぎる送信ごとの番号は断る。番号なしは、確認用のデータの投入だけで使う。 */
  private static @Nullable FieldErrors checkKey(@Nullable String key) {
    if (key == null) {
      return null;
    }
    var errors = new FieldErrors();
    if (key.isEmpty() || key.length() > PurchaseLimits.MAX_KEY_LENGTH) {
      errors.add("submissionKey", "送信の番号が正しくありません。画面を開き直してください。");
      return errors;
    }
    return null;
  }

  private static void checkDate(FieldErrors errors, @Nullable LocalDate date) {
    if (date == null) {
      errors.add("expectedArrivalDate", "入荷予定日を入れてください。");
    }
  }

  private static void addProblems(FieldErrors errors, List<Problem> problems) {
    problems.forEach(problem -> errors.add(problem.field(), problem.message()));
  }

  /** 取引の中で、今どの段にいるか。失敗したときの出来事に、段の名前を残す。 */
  static final class Stage {
    private String name = "start";

    void is(String name) {
      this.name = name;
    }

    String name() {
      return name;
    }
  }

  /**
   * 4 つの書き込みの入口。門と取引を通し、待ちきれなかったときは lock-timeout にし、途中で失敗したときは段の名前を残す。
   *
   * <p>同時に届いた同じ送信ごとの番号の例外は、呼んだ側が 1 回目の内容へ直す。
   */
  private <T> Result<T> execute(Actor actor, String kind, Function<Stage, Result<T>> work) {
    var stage = new Stage();
    var started = System.nanoTime();
    try {
      return transactions.runChangingStock(actor, () -> work.apply(stage));
    } catch (DuplicateKeyException e) {
      throw e;
    } catch (BusyException e) {
      return busy(kind, "gate", started);
    } catch (CannotCreateTransactionException e) {
      return busy(kind, "connection", started);
    } catch (RuntimeException e) {
      var cause = causeOf(e);
      if (cause != null) {
        return busy(kind, cause, started);
      }
      LOG.atError()
          .addKeyValue("event", "purchase.failed")
          .addKeyValue("kind", kind)
          .addKeyValue("stage", stage.name())
          .addKeyValue("exception", e.getClass().getName())
          .log("発注の操作が途中で失敗し、取り消しました。");
      throw e;
    }
  }

  private static <T> Result<T> busy(String kind, String cause, long started) {
    var waited = Duration.ofNanos(System.nanoTime() - started).toMillis();
    LOG.atInfo()
        .addKeyValue("event", "purchase.rejected")
        .addKeyValue("kind", kind)
        .addKeyValue("reason", LOCK_TIMEOUT)
        .addKeyValue("cause", cause)
        .addKeyValue("waited", waited)
        .log("発注の操作を断りました。");
    return Result.refused(LOCK_TIMEOUT, cause);
  }

  /** 行の待ち時間切れ、行き詰まり、つなぎの失敗だけを、待ちきれなかったこととして扱う。 */
  private static @Nullable String causeOf(Throwable failure) {
    for (var cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof SQLException sql && sql.getSQLState() != null) {
        var state = sql.getSQLState();
        if (state.equals("55P03")) {
          return "lock";
        }
        if (state.equals("40P01")) {
          return "deadlock";
        }
        if (state.startsWith("08")) {
          return "connection";
        }
      }
    }
    return null;
  }

  private <T> Result<T> reported(String kind, Result<T> result) {
    if (!result.isDone()) {
      var reason = result.refusal().reason();
      if (reason.equals(LOCK_TIMEOUT)) {
        return result;
      }
      LOG.atInfo()
          .addKeyValue(
              "event",
              reason.equals(DUPLICATE_SUBMISSION)
                  ? "purchase.duplicate-submission"
                  : "purchase.rejected")
          .addKeyValue("kind", kind)
          .addKeyValue("reason", reason)
          .log("発注の操作を断りました。");
    }
    return result;
  }

  // ---- 読み取り ----

  public Optional<PurchaseOrder> find(String purchaseNumber) {
    return store.find(purchaseNumber);
  }

  /** 一覧。発注番号の新しい順に 50 件ずつ。afterNumber は、直前の画面の最後の番号。 */
  public OrderPage list(StatusFilter filter, @Nullable String afterNumber) {
    var rows = store.list(filter, calendar.today(), afterNumber, OrderPage.SIZE + 1);
    var hasNext = rows.size() > OrderPage.SIZE;
    var shown = hasNext ? rows.subList(0, OrderPage.SIZE) : rows;
    return new OrderPage(List.copyOf(shown), hasNext ? shown.getLast().purchaseNumber() : null);
  }

  public List<PurchaseOrder> openOrdersOf(String itemCode) {
    return store.openOrdersOf(itemCode);
  }

  /** 未入荷（入荷予定日が今日より前の入荷待ち）の数（BR26.1）。 */
  public int countOverdue() {
    return store.countOverdue(calendar.today());
  }

  /** 未入荷を、入荷予定日の古い順、同じ日は発注番号の順に、limit 件まで読む（BR26.1）。 */
  public List<PurchaseOrder> readOverdue(int limit) {
    return store.readOverdue(calendar.today(), limit);
  }

  /** 入荷予定日が今日の入荷待ちの数（BR26.2）。 */
  public int countArrivingToday() {
    return store.countArrivingOn(calendar.today());
  }

  /** 発注の画面で選べる、停止していない単品。 */
  public List<Item> activeItems() {
    return catalog.getItems(null).stream().filter(Item::isActive).toList();
  }

  public Optional<Item> findItem(String itemCode) {
    return catalog.getItems(List.of(itemCode)).stream().findFirst();
  }

  // ---- 不足から始める（BR22.2、BR22.3）----

  public Result<PurchaseDraft> draft(
      String itemCode, int shortageQuantity, LocalDate shortageDate) {
    var item = findItem(itemCode);
    if (item.isEmpty()) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    var today = calendar.today();
    var earliest = ArrivalDates.earliest(today, item.get().leadTimeDays());
    var latest = ArrivalDates.latest(today, item.get().leadTimeDays());
    var maximum = OrderQuantities.maximumRequired(item.get().purchaseUnit());
    var isCapped = shortageQuantity > maximum;
    var expected =
        shortageDate.isBefore(earliest)
            ? earliest
            : shortageDate.isAfter(latest) ? latest : shortageDate;
    return Result.done(
        new PurchaseDraft(
            item.get(),
            isCapped ? maximum : Math.max(shortageQuantity, 1),
            expected,
            shortageDate,
            shortageDate.isBefore(earliest),
            isCapped,
            store.openOrdersOf(itemCode)));
  }

  // ---- 余りと廃棄の見込み、影響、不足の比べ（BR28、BR23.4、BR25.2、BR24.5）----

  /** 発注の前の余りと廃棄の見込み。何も保存しない。入力が確かでないうちは断る。 */
  public Result<PurchasePreview> preview(
      String itemCode,
      @Nullable Integer required,
      @Nullable Integer ordered,
      @Nullable LocalDate expected) {
    var item = findItem(itemCode);
    var errors = new FieldErrors();
    if (item.isEmpty()) {
      errors.add("itemCode", "登録されている単品を選んでください。");
      return errors.toResult();
    }
    var today = calendar.today();
    addProblems(errors, OrderQuantities.check(required, ordered, item.get().purchaseUnit()));
    if (expected == null) {
      checkDate(errors, null);
    } else {
      addProblems(errors, ArrivalDates.checkExpected(expected, today, item.get().leadTimeDays()));
    }
    if (!errors.isEmpty() || required == null || expected == null) {
      return errors.toResult();
    }
    var orderedQuantity =
        OrderQuantities.orderedOrMinimum(ordered, required, item.get().purchaseUnit());
    var surplus = Differences.surplus(orderedQuantity, required);
    var arrival = new PlannedArrival(PREVIEW_NUMBER, itemCode, expected, orderedQuantity);
    var waste =
        forecast(itemCode, new PlanChange(List.of(), null, List.of(arrival), List.of()), today)
            .map(outcome -> wasteOf(outcome.before(), outcome.after()))
            .orElse(WasteForecast.unavailable());
    return Result.done(
        new PurchasePreview(orderedQuantity, surplus, Differences.surplusText(surplus), waste));
  }

  /** 取り消すと新しく生じる不足（BR23.4）。何も保存しない。 */
  public Result<ImpactPreview> cancelImpact(String purchaseNumber) {
    var order = store.find(purchaseNumber);
    if (order.isEmpty()) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    return Result.done(
        impact(order.get(), new PlanChange(List.of(), null, List.of(), List.of(purchaseNumber))));
  }

  /** 入荷予定日を変えたために新しく生じる不足（BR25.2）。同じ発注番号は、置き換えで二重に数えない。 */
  public Result<ImpactPreview> arrivalImpact(String purchaseNumber, LocalDate newDate) {
    var order = store.find(purchaseNumber);
    if (order.isEmpty()) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    var arrival =
        new PlannedArrival(
            purchaseNumber, order.get().itemCode(), newDate, order.get().orderedQuantity());
    return Result.done(
        impact(order.get(), new PlanChange(List.of(), null, List.of(arrival), List.of())));
  }

  private ImpactPreview impact(PurchaseOrder order, PlanChange change) {
    var today = calendar.today();
    return forecast(order.itemCode(), change, today)
        .map(outcome ->
            new ImpactPreview(
                order,
                true,
                ShortageQuery.newShortages(
                    gapsOf(outcome.before().shortages()), gapsOf(outcome.after().shortages())),
                wasteOf(outcome.before(), outcome.after())))
        .orElse(new ImpactPreview(order, false, List.of(), WasteForecast.unavailable()));
  }

  private Optional<bouquet.stockplanning.SimulationResult> forecast(
      String itemCode, PlanChange change, LocalDate today) {
    try {
      return transactions
          .readWithin(
              FORECAST_LIMIT,
              () ->
                  planning.simulate(List.of(itemCode), change, today, PurchaseLimits.ARRIVAL_DAYS))
          .then(results ->
              Result.done(
                  results.isEmpty()
                      ? Optional.<bouquet.stockplanning.SimulationResult>empty()
                      : Optional.of(results.getFirst())))
          .value();
    } catch (RuntimeException e) {
      LOG.atWarn()
          .addKeyValue("event", "purchase.forecast-failed")
          .addKeyValue("exception", e.getClass().getName())
          .log("見込みを読み込めませんでした。");
      return Optional.empty();
    }
  }

  private static List<ShortageGap> gapsOf(List<Shortage> shortages) {
    return shortages.stream().map(one -> new ShortageGap(one.date(), one.quantity())).toList();
  }

  private static WasteForecast wasteOf(Outcome before, Outcome after) {
    var earlier = totalsByDate(before.wasted());
    var later = totalsByDate(after.wasted());
    var increased = new ArrayList<ShortageGap>();
    for (var entry : later.entrySet()) {
      var grown = entry.getValue() - earlier.getOrDefault(entry.getKey(), 0);
      if (grown > 0) {
        increased.add(new ShortageGap(entry.getKey(), grown));
      }
    }
    var change =
        later.values().stream().mapToInt(Integer::intValue).sum()
            - earlier.values().stream().mapToInt(Integer::intValue).sum();
    return new WasteForecast(true, change, List.copyOf(increased));
  }

  private static Map<LocalDate, Integer> totalsByDate(List<Wasted> wasted) {
    var totals = new TreeMap<LocalDate, Integer>();
    wasted.forEach(one -> totals.merge(one.date(), one.quantity(), Integer::sum));
    return new HashMap<>(totals)
        .entrySet().stream()
            .collect(
                java.util.stream.Collectors.toMap(
                    Map.Entry::getKey, Map.Entry::getValue, Integer::sum, TreeMap::new));
  }

  /** 今の不足を、日付と本数で返す。入荷の記録の前に読み、確定の応答で運ぶ（BR24.5）。 */
  public List<ShortageGap> shortagesOf(String itemCode) {
    return gapsOf(
        planning
            .listShortages(List.of(itemCode), calendar.today(), PurchaseLimits.ARRIVAL_DAYS)
            .value());
  }

  /** 運んだ前の不足と、今の不足を比べる。比べられなければ、理由を添える。確定には影響しない。 */
  public ShortageComparison compare(
      String itemCode, @Nullable String item, @Nullable String pairs, int queryLength) {
    var parsed = ShortageQuery.parse(itemCode, item, pairs, queryLength);
    if (!parsed.isValid()) {
      logSkipped(parsed.reason());
      return new ShortageComparison(false, parsed.reason(), List.of());
    }
    try {
      return new ShortageComparison(
          true, "", ShortageQuery.newShortages(parsed.gaps(), shortagesOf(itemCode)));
    } catch (RuntimeException e) {
      logSkipped("read-failed");
      return new ShortageComparison(false, "read-failed", List.of());
    }
  }

  private static void logSkipped(String reason) {
    LOG.atInfo()
        .addKeyValue("event", "purchase.compare-skipped")
        .addKeyValue("reason", reason)
        .log("入荷の前後の不足を比べられませんでした。");
  }
}
