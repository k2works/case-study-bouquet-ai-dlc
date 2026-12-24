package bouquet.ordering;

import bouquet.accounts.CustomerAccounts;
import bouquet.catalog.Catalog;
import bouquet.catalog.CatalogKind;
import bouquet.catalog.LockMode;
import bouquet.catalog.Product;
import bouquet.catalog.RecipeLine;
import bouquet.ordering.OrderNumbers.ExhaustedException;
import bouquet.ordering.calculation.DeliveryDates;
import bouquet.ordering.calculation.NearestDates;
import bouquet.ordering.calculation.OrderInputRules;
import bouquet.ordering.calculation.OrderLimits;
import bouquet.shared.Actor;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.FieldErrors;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.database.BusyException;
import bouquet.shared.database.Transactions;
import bouquet.stockplanning.ItemQuantity;
import bouquet.stockplanning.StockPlanning;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.CannotCreateTransactionException;

/**
 * 注文の確定（BR31.2、BR31.5、BR31.8）。
 *
 * <p>取引の前に、読み取りだけで、送信ごとの番号、商品、届け日、入力を確かめる。取引は、確定の門（{@link OrderGate}）を通ってから、 在庫と計画を変える門 （{@code
 * runChangingStock}）の中の 1 つで行い、押さえる順は、得意先、単品（コードの順）、商品、注文番号、使用予定、受注、印、下書きの削除。
 */
@Service
class OrderConfirmation {
  private static final Logger LOG = LoggerFactory.getLogger(OrderConfirmation.class);

  /** 待ちきれなかった理由（取り決めの名前）。 */
  public static final String LOCK_TIMEOUT = "lock-timeout";

  static final String NOT_ORDERABLE = "この花束は、現在お受けしていません。";
  static final String TRY_AGAIN = "try-again";
  static final String EXHAUSTED = "order-number-exhausted";

  /** 構成が取引の前と違っていた。1 回だけやり直す。 */
  private static final String RECIPE_CHANGED = "recipe-changed";

  private final CustomerAccounts customers;
  private final Catalog catalog;
  private final StockPlanning planning;
  private final Transactions transactions;
  private final OrderStore store;
  private final OrderNumbers numbers;
  private final OrderGate gate;
  private final OrderDrafts drafts;
  private final BusinessCalendar calendar;
  private final Clock clock;

  OrderConfirmation(
      CustomerAccounts customers,
      Catalog catalog,
      StockPlanning planning,
      Transactions transactions,
      OrderStore store,
      OrderNumbers numbers,
      OrderGate gate,
      OrderDrafts drafts,
      BusinessCalendar calendar,
      Clock clock) {
    this.customers = customers;
    this.catalog = catalog;
    this.planning = planning;
    this.transactions = transactions;
    this.store = store;
    this.numbers = numbers;
    this.gate = gate;
    this.drafts = drafts;
    this.calendar = calendar;
    this.clock = clock;
  }

  /** 注文を確定する。 */
  Result<Confirmed> confirm(Actor actor, OrderRequest request) {
    var key = request.submissionKey();
    if (key.isBlank() || key.length() > 100) {
      var errors = new FieldErrors();
      errors.add("submissionKey", "もう一度、確定の画面を開き直してください。");
      return errors.toResult();
    }
    var checked =
        OrderInputRules.check(
            request.recipientName(),
            request.recipientAddress(),
            request.recipientPhone(),
            request.senderName(),
            request.message());
    // (a) 同じ送信ごとの番号の受注が、すでにあるか。商品の停止や日付の変化より前に確かめる。
    var duplicate = existing(actor, request, checked);
    if (duplicate.isPresent()) {
      return duplicate.get();
    }
    var today = calendar.today();
    var errors = new FieldErrors();
    var orderable = orderableProduct(request.productCode());
    if (orderable.isEmpty()) {
      errors.add("productCode", NOT_ORDERABLE);
    }
    if (request.deliveryDate() == null) {
      errors.add("deliveryDate", "お届け日を選んでください。");
    } else if (!DeliveryDates.isInRange(today, request.deliveryDate())) {
      errors.add("deliveryDate", rangeMessage(today));
    }
    checked.problems().forEach(problem -> errors.add(problem.field(), problem.message()));
    // 入力は、直す点があっても残す。
    keepDraft(actor, request);
    if (!errors.isEmpty()) {
      return errors.toResult();
    }
    return decide(actor, request, checked.checked(), orderable.orElseThrow(), today);
  }

  /** 確かめの画面のための読み取り。直す点があれば示し、なければ内容を返す。入力は下書きに残す。確定はしない。 */
  Result<Review> review(Actor actor, OrderRequest request) {
    var checked =
        OrderInputRules.check(
            request.recipientName(),
            request.recipientAddress(),
            request.recipientPhone(),
            request.senderName(),
            request.message());
    var today = calendar.today();
    var errors = new FieldErrors();
    var orderable = orderableProduct(request.productCode());
    if (orderable.isEmpty()) {
      errors.add("productCode", NOT_ORDERABLE);
    }
    if (request.deliveryDate() == null) {
      errors.add("deliveryDate", "お届け日を選んでください。");
    } else if (!DeliveryDates.isInRange(today, request.deliveryDate())) {
      errors.add("deliveryDate", rangeMessage(today));
    }
    checked.problems().forEach(problem -> errors.add(problem.field(), problem.message()));
    keepDraft(actor, request);
    if (!errors.isEmpty()) {
      return errors.toResult();
    }
    var product = orderable.orElseThrow();
    var delivery = request.deliveryDate();
    return Result.done(
        new Review(
            product.productCode(),
            product.name(),
            product.priceIncludingTax(),
            delivery,
            DeliveryDates.shipDateOf(delivery),
            checked.checked()));
  }

  private Result<Confirmed> decide(
      Actor actor,
      OrderRequest request,
      OrderInputRules.Checked checked,
      Product product,
      java.time.LocalDate today) {
    var started = System.nanoTime();
    var itemCodes =
        product.recipe().stream()
            .map(RecipeLine::itemCode)
            .collect(java.util.stream.Collectors.toCollection(TreeSet::new));
    var isUsed =
        catalog.findProduct(product.productCode()).map(found -> found.isUsed()).orElse(false);
    var waited = new long[1];
    var transacted = new long[1];
    Result<Confirmed> result;
    try {
      result =
          gate.run(() -> {
            waited[0] = System.nanoTime();
            var inside = new long[1];
            var attempt = inTransaction(actor, request, checked, itemCodes, isUsed, inside);
            if (!attempt.isDone() && attempt.refusal().reason().equals(RECIPE_CHANGED)) {
              // 全部戻したので、構成を読み直して、1 回だけやり直す（NFR7.23）。
              var fresh = orderableProduct(request.productCode());
              if (fresh.isEmpty()) {
                return invalid("productCode", NOT_ORDERABLE);
              }
              var freshCodes =
                  fresh.get().recipe().stream()
                      .map(RecipeLine::itemCode)
                      .collect(java.util.stream.Collectors.toCollection(TreeSet::new));
              var freshUsed =
                  catalog
                      .findProduct(request.productCode())
                      .map(found -> found.isUsed())
                      .orElse(false);
              attempt = inTransaction(actor, request, checked, freshCodes, freshUsed, inside);
              if (!attempt.isDone() && attempt.refusal().reason().equals(RECIPE_CHANGED)) {
                attempt = Result.refused(TRY_AGAIN);
              }
            }
            transacted[0] = inside[0];
            return attempt;
          });
    } catch (DuplicateKeyException e) {
      // 得意先の押さえの後の確かめを通り抜けた場合の備え。取引の外で、1 回目の結果を読み直す。
      var first = store.findBySubmissionKey(request.submissionKey());
      if (first.isPresent() && first.get().customerId().equals(actor.id())) {
        return Result.done(new Confirmed(first.get(), true));
      }
      throw e;
    } catch (BusyException e) {
      return busy("gate", started);
    } catch (CannotCreateTransactionException | CannotGetJdbcConnectionException e) {
      return busy("connection", started);
    } catch (ExhaustedException e) {
      return Result.refused(EXHAUSTED);
    } catch (RuntimeException e) {
      var cause = causeOf(e);
      if (cause != null) {
        return busy(cause, started);
      }
      LOG.atError()
          .addKeyValue("event", "order.failed")
          .addKeyValue("exception", e.getClass().getName())
          .setCause(e)
          .log("注文の確定が途中で失敗し、取り消しました。");
      throw e;
    }
    var millis = Duration.ofNanos(System.nanoTime() - started).toMillis();
    if (result.isDone()) {
      LOG.atInfo()
          .addKeyValue("event", "order.confirmed")
          .addKeyValue("millis", millis)
          .addKeyValue("waitMillis", Duration.ofNanos(waited[0] - started).toMillis())
          .addKeyValue("txMillis", Duration.ofNanos(transacted[0]).toMillis())
          .addKeyValue("orderNumber", result.value().order().orderNumber())
          .log("注文を確定しました。");
      return result;
    }
    if (result.refusal().reason().equals(StockPlanning.MATERIALS_NOT_AVAILABLE)) {
      return Result.refused(
          StockPlanning.MATERIALS_NOT_AVAILABLE,
          alternatives(product, request.deliveryDate(), today));
    }
    return result;
  }

  private Result<Confirmed> inTransaction(
      Actor actor,
      OrderRequest request,
      OrderInputRules.Checked checked,
      Set<String> itemCodes,
      boolean isUsed,
      long[] inside) {
    var begun = System.nanoTime();
    try {
      return transactions.runChangingStock(
          actor, () -> withLocks(actor, request, checked, itemCodes, isUsed));
    } finally {
      inside[0] = System.nanoTime() - begun;
    }
  }

  private Result<Confirmed> withLocks(
      Actor actor,
      OrderRequest request,
      OrderInputRules.Checked checked,
      Set<String> itemCodes,
      boolean isUsed) {
    // 1. 得意先を更新の押さえで押さえる。
    var active = customers.requireActiveCustomer(actor);
    if (!active.isDone()) {
      return Result.refused(active.refusal().reason());
    }
    // 2. 先の確定の結果を見る（READ COMMITTED）。
    var first = store.findBySubmissionKey(request.submissionKey());
    if (first.isPresent()) {
      return sameContent(actor, request, checked, first.get());
    }
    // 3. 構成の単品を、コードの順に押さえる。
    var items = catalog.lockItems(itemCodes);
    // 4. 商品を押さえて、構成を読み直す。
    var locked =
        catalog.lockProduct(request.productCode(), isUsed ? LockMode.SHARED : LockMode.UPDATE);
    if (locked.isEmpty()
        || !locked.get().isActive()
        || items.size() != itemCodes.size()
        || items.stream().anyMatch(item -> !item.isActive())) {
      return invalid("productCode", NOT_ORDERABLE);
    }
    var product = locked.get();
    var recipeCodes =
        product.recipe().stream()
            .map(RecipeLine::itemCode)
            .collect(java.util.stream.Collectors.toCollection(TreeSet::new));
    if (!recipeCodes.equals(itemCodes)) {
      return Result.refused(RECIPE_CHANGED);
    }
    // 5. 注文番号を取る（押さえを持たない）。
    var number = numbers.next();
    var shipDate = DeliveryDates.shipDateOf(request.deliveryDate());
    var materials =
        product.recipe().stream()
            .map(line -> new OrderMaterial(line.itemCode(), line.quantity()))
            .toList();
    // 6. 判定して、使用予定を置く。
    var uses = materials.stream().map(m -> new ItemQuantity(m.itemCode(), m.quantity())).toList();
    var reserved = planning.reserveUses(number, shipDate, uses);
    if (!reserved.isDone()) {
      return Result.refused(reserved.refusal().reason(), reserved.refusal().details());
    }
    // 7. 受注と、構成と価格の写しを作る。
    var order =
        new Order(
            number,
            actor.id(),
            request.submissionKey(),
            product.productCode(),
            product.name(),
            product.priceIncludingTax(),
            materials,
            request.deliveryDate(),
            shipDate,
            checked.recipientName(),
            checked.recipientAddress(),
            checked.recipientPhone(),
            checked.senderName(),
            checked.message(),
            "accepted",
            clock.instant(),
            null,
            null,
            null,
            1);
    store.insert(order);
    // 8. 初めての使用の印。
    catalog.markUsed(CatalogKind.PRODUCT, product.productCode());
    materials.forEach(material -> catalog.markUsed(CatalogKind.ITEM, material.itemCode()));
    // 9. 下書きを消す。
    drafts.deleteDraftOfCustomer(actor.id());
    return Result.done(new Confirmed(order, false));
  }

  // ---- 二重の送信 ----

  private Optional<Result<Confirmed>> existing(
      Actor actor, OrderRequest request, OrderInputRules.Outcome checked) {
    return store
        .findBySubmissionKey(request.submissionKey())
        .map(order -> sameContent(actor, request, checked.checked(), order, checked.isValid()));
  }

  private static Result<Confirmed> sameContent(
      Actor actor, OrderRequest request, OrderInputRules.Checked checked, Order order) {
    return sameContent(actor, request, checked, order, true);
  }

  /** 同じ番号の受注がある。同じ得意先で、中身が同じなら 1 回目の結果、違えば断る。ほかの得意先には中身を返さない。 */
  private static Result<Confirmed> sameContent(
      Actor actor,
      OrderRequest request,
      OrderInputRules.Checked checked,
      Order order,
      boolean isChecked) {
    if (!order.customerId().equals(actor.id())) {
      return invalid("submissionKey", "もう一度、確定の画面を開き直してください。");
    }
    var isSame =
        isChecked
            && order.productCode().equals(request.productCode())
            && order.deliveryDate().equals(request.deliveryDate())
            && java.util.Objects.equals(order.recipientName(), checked.recipientName())
            && java.util.Objects.equals(order.recipientAddress(), checked.recipientAddress())
            && java.util.Objects.equals(order.recipientPhone(), checked.recipientPhone())
            && java.util.Objects.equals(order.senderName(), checked.senderName())
            && java.util.Objects.equals(order.message(), checked.message());
    if (!isSame) {
      return invalid("submissionKey", "この送信は、すでに別の内容で受け付けています。確定の画面を開き直してください。");
    }
    return Result.done(new Confirmed(order, true));
  }

  private static <T> Result<T> invalid(String field, String message) {
    var errors = new FieldErrors();
    errors.add(field, message);
    return errors.toResult();
  }

  // ---- 読み取り ----

  private Optional<Product> orderableProduct(String productCode) {
    return catalog.listOrderableProducts().stream()
        .filter(product -> product.productCode().equals(productCode))
        .findFirst();
  }

  private static String rangeMessage(java.time.LocalDate today) {
    return "お届け日は %s から %s の間で選んでください。"
        .formatted(
            DeliveryDates.earliest(today)
                .format(java.time.format.DateTimeFormatter.ofPattern("M月d日")),
            DeliveryDates.latest(today)
                .format(java.time.format.DateTimeFormatter.ofPattern("M月d日")));
  }

  private void keepDraft(Actor actor, OrderRequest request) {
    drafts.saveDraft(
        actor.id(),
        new OrderDraft(
            request.productCode(),
            request.deliveryDate(),
            request.recipientName(),
            request.recipientAddress(),
            request.recipientPhone(),
            request.senderName(),
            request.message(),
            null));
  }

  /** 取引を戻し、門と押さえを手放した後の、読み取りの取引で、近い日を計算する。計算が失敗しても、断りの案内は出す。 */
  private Alternatives alternatives(
      Product product, java.time.LocalDate chosen, java.time.LocalDate today) {
    try {
      var uses =
          product.recipe().stream()
              .map(line -> new ItemQuantity(line.itemCode(), line.quantity()))
              .toList();
      var from = DeliveryDates.shipDateOf(DeliveryDates.earliest(today));
      var to = DeliveryDates.shipDateOf(DeliveryDates.latest(today));
      var acceptable =
          planning.judgeShipDates(uses, from, to, null).stream()
              .filter(dated -> dated.judgement().acceptable())
              .map(dated -> DeliveryDates.deliveryDateOf(dated.shipDate()))
              .toList();
      return new Alternatives(
          NearestDates.nearest(chosen, acceptable, OrderLimits.NEAREST_COUNT), true);
    } catch (RuntimeException e) {
      LOG.atError()
          .addKeyValue("event", "order.alternatives-failed")
          .setCause(e)
          .log("近い日の案内を計算できませんでした。");
      return new Alternatives(List.of(), false);
    }
  }

  // ---- 待ちきれなかったこと ----

  private static <T> Result<T> busy(String cause, long started) {
    var waited = Duration.ofNanos(System.nanoTime() - started).toMillis();
    LOG.atInfo()
        .addKeyValue("event", "order.rejected")
        .addKeyValue("reason", LOCK_TIMEOUT)
        .addKeyValue("cause", cause)
        .addKeyValue("waited", waited)
        .log("注文の確定を断りました。");
    return Result.refused(LOCK_TIMEOUT, cause);
  }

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

  /** 使わない参照を残さないための、断りの種類の確認。 */
  static boolean isBusy(Refusal refusal) {
    return refusal.reason().equals(LOCK_TIMEOUT);
  }
}
