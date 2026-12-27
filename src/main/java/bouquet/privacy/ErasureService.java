package bouquet.privacy;

import bouquet.accounts.CustomerAccounts;
import bouquet.accounts.CustomerRecord;
import bouquet.operationlog.NewEntry;
import bouquet.ordering.UnshippedOrder;
import bouquet.privacy.ErasureProbe.Point;
import bouquet.privacy.calculation.ErasureProgress;
import bouquet.privacy.calculation.ErasureRules;
import bouquet.shared.Actor;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 個人情報を消す求めの手順（BR46.2 の 1 から 7、BR46.3、BR46.5、BR46.6）。
 *
 * <p>求めを記録し、得意先を使えなくし、出荷前の受注がないことを確かめてから、1 つの取引で消す。出荷前の受注があれば何も消さず、 得意先を戻す。同じ得意先は順番待ちで 1
 * つずつ、違う得意先は同時に 2 件まで。順番待ちと門の待ちは、合わせて 1 つの 5 秒の予算。
 */
@Component
class ErasureService {
  private static final Logger LOG = LoggerFactory.getLogger(ErasureService.class);
  private static final ZoneId JAPAN = ZoneId.of("Asia/Tokyo");

  /** 求めを記録できないため、何も行っていない。 */
  static final String LEDGER_UNAVAILABLE = "ledger-unavailable";

  /** 受注が上限を超える。 */
  static final String TOO_MANY_ORDERS = "too-many-orders";

  static final String COMPLETED_KIND = "customer.erasure-completed";
  static final String DECLINED_KIND = "customer.erasure-declined";

  private static final String TARGET_KIND = "得意先";

  private final ErasureStore store;
  private final ErasureLedger ledger;
  private final ErasureGate gate;
  private final ErasureQueue queue;
  private final ErasureProbe probe;
  private final Clock clock;

  ErasureService(
      ErasureStore store,
      ErasureLedger ledger,
      ErasureGate gate,
      ErasureQueue queue,
      ErasureProbe probe,
      Clock clock) {
    this.store = store;
    this.ledger = ledger;
    this.gate = gate;
    this.queue = queue;
    this.probe = probe;
    this.clock = clock;
  }

  /**
   * 求めを受けて、手順を進める。
   *
   * @param requester 求めた担当者。続きを行う仕組み自身のときは system
   * @param version 小窓を開いたときの得意先の版。続き（もう一度行う）では null で、比べない
   */
  Result<ErasureOutcome> erase(Actor requester, String customerId, @Nullable Integer version) {
    var started = System.nanoTime();
    return logged(
        customerId, started, guarded(customerId, () -> proceed(requester, customerId, version)));
  }

  /** 結果を動作の記録に 1 件残す。得意先の番号（無作為の値）と件数と時間だけ。氏名、注文番号は入れない（NFR10.35）。 */
  private Result<ErasureOutcome> logged(
      String customerId, long started, Result<ErasureOutcome> result) {
    var millis = (System.nanoTime() - started) / 1_000_000;
    if (!(result instanceof Result.Done<ErasureOutcome> done)) {
      LOG.atInfo()
          .addKeyValue("event", "privacy.erasure-rejected")
          .addKeyValue("customerId", customerId)
          .addKeyValue("reason", result.refusal().reason())
          .addKeyValue("millis", millis)
          .log("消す求めを断りました。");
      return result;
    }
    var outcome = done.value();
    switch (outcome.result()) {
      case COMPLETED ->
          LOG.atInfo()
              .addKeyValue("event", "privacy.erasure-completed")
              .addKeyValue("customerId", customerId)
              .addKeyValue("millis", millis)
              .addKeyValue("orderCount", outcome.erasedOrderCount())
              .log("個人情報を消しました。");
      case DECLINED ->
          LOG.atInfo()
              .addKeyValue("event", "privacy.erasure-declined")
              .addKeyValue("customerId", customerId)
              .addKeyValue("reason", "unshipped")
              .addKeyValue("unshippedCount", outcome.unshippedOrders().size())
              .log("出荷前の受注があるため、消しませんでした。");
      case ALREADY_ERASED, IN_PROGRESS, INTERRUPTED ->
          LOG.atInfo()
              .addKeyValue("event", "privacy.erasure-rejected")
              .addKeyValue("customerId", customerId)
              .addKeyValue("reason", outcome.result().name().toLowerCase(java.util.Locale.ROOT))
              .addKeyValue("millis", millis)
              .log("消す求めを進められませんでした。");
    }
    return result;
  }

  /**
   * 止まった求めの続き（もう一度行う）。版は比べない。
   *
   * <p>終わっていない求めがあれば続きから進める。行わなかったで得意先が使えないままなら、使える状態に戻す。どちらもなければ not-found。
   */
  Result<ErasureOutcome> resume(Actor requester, String customerId) {
    var started = System.nanoTime();
    LOG.atInfo()
        .addKeyValue("event", "privacy.erasure-resumed")
        .addKeyValue("customerId", customerId)
        .log("止まった求めの続きを行います。");
    return logged(
        customerId, started, guarded(customerId, () -> resumeInside(requester, customerId)));
  }

  /** 小窓の中身。読み取りだけ。ない得意先は not-found。求めの記録が読めなければ、途中の求めはなしとして示す。 */
  Result<ErasurePreview> preview(String customerId) {
    var found = store.findCustomer(customerId);
    if (found.isEmpty()) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    var inProgress = ErasurePreview.InProgress.NONE;
    try {
      var open = ledger.openRequestOf(customerId);
      if (open.isPresent()) {
        inProgress =
            open.get().reading().progress() == ErasureProgress.EXECUTING
                ? ErasurePreview.InProgress.EXECUTING
                : ErasurePreview.InProgress.CHECKING;
      }
    } catch (LedgerWriteException e) {
      LOG.atWarn().addKeyValue("event", "ledger.read-failed").log("求めの記録を読めませんでした。");
    }
    return Result.done(
        new ErasurePreview(
            customerId,
            store.countOrders(customerId),
            store.unshipped(customerId),
            inProgress,
            found.get().isAnonymized()));
  }

  /** 止まっている求め。古い求めの順。氏名は持たない。 */
  List<StalledErasureRow> listStalled() {
    return stalled().stream()
        .map(stalledRequest ->
            new StalledErasureRow(stalledRequest.customerId(), stalledRequest.on()))
        .toList();
  }

  /** 止まっている求めを、古い順に 1 件ずつ続ける。続きに失敗した求めは残し、次へ進む。 */
  Resumption resumeStalled() {
    return resumeStalled(java.time.Duration.ZERO);
  }

  /** 止まっている求めを続ける。最後に書いてから staleAfter 以上たっていない求めは、いま動いているかもしれないので続けない（手で動かすとき。BR50.1）。 */
  Resumption resumeStalled(java.time.Duration staleAfter) {
    var attempted = 0;
    var succeeded = 0;
    for (var request : stalled()) {
      if (!staleAfter.isZero()
          && ledger.sinceLastWrite(request.requestId(), clock.instant()).compareTo(staleAfter)
              < 0) {
        continue;
      }
      attempted++;
      try {
        var result = resume(Actor.system("erasure-resume"), request.customerId());
        if (result instanceof Result.Done<ErasureOutcome> done
            && done.value().result() != ErasureOutcome.Kind.INTERRUPTED
            && done.value().result() != ErasureOutcome.Kind.IN_PROGRESS) {
          succeeded++;
        }
      } catch (RuntimeException e) {
        LOG.atWarn()
            .addKeyValue("event", "privacy.erasure-resume-failed")
            .addKeyValue("customerId", request.customerId())
            .setCause(e)
            .log("止まった求めの続きに失敗しました。求めは残します。");
      }
    }
    return new Resumption(attempted, succeeded, attempted - succeeded);
  }

  private record Stalled(String customerId, LocalDate on, String requestId) {}

  private List<Stalled> stalled() {
    var latest = new java.util.HashMap<String, ErasureLedger.Request>();
    for (var request : ledger.scan()) {
      var customerId = request.reading().customerId();
      if (customerId == null || request.reading().progress() == null) {
        continue;
      }
      latest.merge(customerId, request, ErasureService::newer);
    }
    return latest.values().stream()
        .filter(this::isStalled)
        .map(request ->
            new Stalled(
                request.reading().customerId(), request.reading().on(), request.requestId()))
        .sorted(java.util.Comparator.comparing(Stalled::on).thenComparing(Stalled::requestId))
        .toList();
  }

  private static ErasureLedger.Request newer(ErasureLedger.Request a, ErasureLedger.Request b) {
    var byDay = a.reading().on().compareTo(b.reading().on());
    if (byDay != 0) {
      return byDay > 0 ? a : b;
    }
    return a.requestId().compareTo(b.requestId()) >= 0 ? a : b;
  }

  /** 終わっていない求め、または行わなかったで得意先が使えないまま残っているもの。 */
  private boolean isStalled(ErasureLedger.Request request) {
    var progress = request.reading().progress();
    if (progress == ErasureProgress.CHECKING || progress == ErasureProgress.EXECUTING) {
      return true;
    }
    if (progress != ErasureProgress.DECLINED) {
      return false;
    }
    return store
        .findCustomer(request.reading().customerId())
        .map(customer -> !customer.isActive() && !customer.isAnonymized())
        .orElse(false);
  }

  private Result<ErasureOutcome> resumeInside(Actor requester, String customerId) {
    var found = store.findCustomer(customerId);
    if (found.isEmpty()) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    Optional<ErasureLedger.Request> open;
    Optional<ErasureLedger.Request> latest;
    try {
      open = ledger.openRequestOf(customerId);
      latest = ledger.latestRequestOf(customerId);
    } catch (LedgerWriteException e) {
      return Result.refused(LEDGER_UNAVAILABLE);
    }
    if (open.isPresent() || found.get().isAnonymized()) {
      return proceed(requester, customerId, null);
    }
    var isDeclinedAndStopped =
        latest.isPresent()
            && latest.get().reading().progress() == ErasureProgress.DECLINED
            && !found.get().isActive();
    if (!isDeclinedAndStopped) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    if (!restoreCustomer(requester, customerId, 0)) {
      return Result.done(ErasureOutcome.of(ErasureOutcome.Kind.INTERRUPTED));
    }
    return Result.done(
        new ErasureOutcome(ErasureOutcome.Kind.DECLINED, store.unshipped(customerId), 0));
  }

  /** 順番待ちと門を通って動かす。待ちきれなければ、結果か拒みにする。 */
  private Result<ErasureOutcome> guarded(String customerId, Supplier<Result<ErasureOutcome>> work) {
    var budget = new WaitBudget(WaitBudget.DEFAULT);
    try {
      return queue.run(customerId, budget, () -> gate.run(budget, work));
    } catch (ErasureQueue.NotYourTurnException e) {
      return Result.done(ErasureOutcome.of(ErasureOutcome.Kind.IN_PROGRESS));
    } catch (RuntimeException e) {
      var cause = WaitFailures.causeOf(e);
      if (cause == null) {
        throw e;
      }
      LOG.atInfo()
          .addKeyValue("event", "privacy.erasure-lock-timeout")
          .addKeyValue("cause", cause)
          .log("個人情報を消す求めが、待ちきれませんでした。");
      return Result.refused(WaitFailures.LOCK_TIMEOUT, cause);
    }
  }

  private Result<ErasureOutcome> proceed(
      Actor requester, String customerId, @Nullable Integer version) {
    var found = store.findCustomer(customerId);
    if (found.isEmpty()) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    Optional<ErasureLedger.Request> open;
    try {
      open = ledger.openRequestOf(customerId);
    } catch (LedgerWriteException e) {
      return Result.refused(LEDGER_UNAVAILABLE);
    }
    if (found.get().isAnonymized()) {
      return finishErased(open);
    }
    if (open.isEmpty() && version != null && version != found.get().version()) {
      return Result.refused(Refusal.CHANGED_BY_OTHER);
    }
    var requestId = open.map(ErasureLedger.Request::requestId).orElse(null);
    var progress = open.map(request -> request.reading().progress()).orElse(null);
    if (requestId == null) {
      if (isTooMany(customerId)) {
        return Result.refused(TOO_MANY_ORDERS);
      }
      requestId = ErasureLedger.newRequestId();
      if (!write(requestId, customerId, ErasureProgress.CHECKING, Optional.empty())) {
        return Result.refused(LEDGER_UNAVAILABLE);
      }
      progress = ErasureProgress.CHECKING;
      probe.reached(Point.P1_REQUEST_RECORDED);
    }
    if (progress == ErasureProgress.CHECKING) {
      var checked = check(requester, customerId, requestId);
      if (checked != null) {
        return checked;
      }
    }
    return execute(requester, customerId, requestId);
  }

  /** すでに消してある。消す取引の後、完了を書く前に止まっていた求めがあれば、完了を書いて終える。 */
  private Result<ErasureOutcome> finishErased(Optional<ErasureLedger.Request> open) {
    if (open.isPresent() && open.get().reading().progress() == ErasureProgress.EXECUTING) {
      var customerId = open.get().reading().customerId();
      if (customerId != null
          && !write(
              open.get().requestId(), customerId, ErasureProgress.COMPLETED, Optional.empty())) {
        return Result.done(ErasureOutcome.of(ErasureOutcome.Kind.INTERRUPTED));
      }
    }
    return Result.done(ErasureOutcome.of(ErasureOutcome.Kind.ALREADY_ERASED));
  }

  /** 得意先を使えなくし、出荷前の受注を確かめ、実行すると決める。ここで結果が決まるなら、その結果を返す。 */
  private @Nullable Result<ErasureOutcome> check(
      Actor requester, String customerId, String requestId) {
    var suspended = store.suspendCustomer(customerId);
    if (suspended instanceof Result.Refused<Integer> refused) {
      return switch (refused.refusal().reason()) {
        case CustomerAccounts.SUSPEND_TIMEOUT ->
            decline(
                requestId,
                customerId,
                CustomerAccounts.SUSPEND_TIMEOUT,
                List.of(),
                requester,
                false);
        case CustomerAccounts.ALREADY_ERASED ->
            Result.done(ErasureOutcome.of(ErasureOutcome.Kind.ALREADY_ERASED));
        default -> Result.refused(refused.refusal().reason());
      };
    }
    probe.reached(Point.P2_CUSTOMER_SUSPENDED);
    if (isTooMany(customerId)) {
      var declined = decline(requestId, customerId, TOO_MANY_ORDERS, List.of(), requester, true);
      return declined instanceof Result.Done<ErasureOutcome>
          ? Result.refused(TOO_MANY_ORDERS)
          : declined;
    }
    var unshipped = store.unshipped(customerId);
    if (!unshipped.isEmpty()) {
      return decline(requestId, customerId, "unshipped", unshipped, requester, true);
    }
    if (!write(requestId, customerId, ErasureProgress.EXECUTING, Optional.empty())) {
      return Result.done(ErasureOutcome.of(ErasureOutcome.Kind.INTERRUPTED));
    }
    probe.reached(Point.P3_EXECUTING_WRITTEN);
    return null;
  }

  /**
   * 行わなかったを書く。得意先を止めてあるときは、続けて得意先を戻し、記録を足す。
   *
   * @param isSuspended 得意先を止めてあるか。止められなかったときは false で、戻すものがない
   */
  private Result<ErasureOutcome> decline(
      String requestId,
      String customerId,
      String reason,
      List<UnshippedOrder> unshipped,
      Actor requester,
      boolean isSuspended) {
    if (!write(requestId, customerId, ErasureProgress.DECLINED, Optional.of(reason))) {
      return Result.done(ErasureOutcome.of(ErasureOutcome.Kind.INTERRUPTED));
    }
    probe.reached(Point.P6_DECLINED_WRITTEN);
    if (isSuspended && !restoreCustomer(requester, customerId, unshipped.size())) {
      return Result.done(ErasureOutcome.of(ErasureOutcome.Kind.INTERRUPTED));
    }
    return Result.done(new ErasureOutcome(ErasureOutcome.Kind.DECLINED, unshipped, 0));
  }

  /** 得意先を使える状態に戻し、「消さなかった」の記録を足す（1 つの取引）。戻せなければ false（続きが戻す）。 */
  private boolean restoreCustomer(Actor requester, String customerId, int unshippedCount) {
    try {
      store.transact(
          requester,
          () -> {
            var resumed = store.resumeCustomer(customerId);
            if (!resumed.isDone()) {
              return Result.<Integer>refused(Refusal.NOT_FOUND);
            }
            store.appendEntry(
                requester,
                new NewEntry(
                    DECLINED_KIND,
                    TARGET_KIND,
                    customerId,
                    null,
                    customerId,
                    "出荷前の受注があるため、個人情報を消さなかった（" + unshippedCount + " 件）",
                    null));
            return Result.done(unshippedCount);
          });
      return true;
    } catch (RuntimeException e) {
      if (WaitFailures.causeOf(e) != null) {
        throw e;
      }
      LOG.atWarn()
          .addKeyValue("event", "privacy.erasure-resume-failed")
          .addKeyValue("customerId", customerId)
          .setCause(e)
          .log("行わなかった後に、得意先を戻せませんでした。続きが戻します。");
      return false;
    }
  }

  /** 終わった（completed）か実行中（executing）の求めの得意先の番号。戻した後の確かめに使う。 */
  java.util.Set<String> erasedCustomerIds() {
    var found = new java.util.TreeSet<String>();
    for (var request : ledger.scan()) {
      var progress = request.reading().progress();
      if (request.reading().customerId() != null
          && (progress == ErasureProgress.COMPLETED || progress == ErasureProgress.EXECUTING)) {
        found.add(request.reading().customerId());
      }
    }
    return found;
  }

  /** 確かめ中（checking）のまま残っている求めの数。 */
  int checkingRequests() {
    return (int)
        ledger.scan().stream()
            .filter(request -> request.reading().progress() == ErasureProgress.CHECKING)
            .count();
  }

  /** 戻した後の消し直しの件数。 */
  record Redone(int erased, int resumed, int restored, int failed) {}

  /**
   * 控えから戻した後に、求めの記録のすべての求めを古い順にもう一度行う（BR49.4）。何度行っても同じ。
   *
   * <p>completed と executing は消す取引から（出荷前の確かめはやり直さない）。checking は確かめ直し。declined は得意先が使える状態であることだけ。
   */
  Redone redoAll() {
    var requester = Actor.system("restore-redo");
    var requests =
        ledger.scan().stream()
            .filter(request -> request.reading().customerId() != null)
            .filter(request -> request.reading().progress() != null)
            .sorted(
                java.util.Comparator.comparing(
                        (ErasureLedger.Request request) -> request.reading().on(),
                        java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder()))
                    .thenComparing(ErasureLedger.Request::requestId))
            .toList();
    var erased = 0;
    var resumed = 0;
    var restored = 0;
    var failed = 0;
    for (var request : requests) {
      var customerId = request.reading().customerId();
      var progress = request.reading().progress();
      try {
        var found = store.findCustomer(customerId);
        if (found.isEmpty()) {
          continue;
        }
        switch (progress) {
          case COMPLETED -> {
            if (!found.get().isAnonymized()) {
              var result = guarded(customerId, () -> eraseOnly(requester, customerId));
              if (result instanceof Result.Done<ErasureOutcome>) {
                erased++;
              } else {
                failed++;
              }
            }
          }
          case EXECUTING, CHECKING -> {
            var result = resume(requester, customerId);
            if (result instanceof Result.Done<ErasureOutcome> done
                && done.value().result() != ErasureOutcome.Kind.INTERRUPTED
                && done.value().result() != ErasureOutcome.Kind.IN_PROGRESS) {
              resumed++;
            } else {
              failed++;
            }
          }
          case DECLINED -> {
            if (!found.get().isActive() && !found.get().isAnonymized()) {
              if (restoreCustomer(requester, customerId, 0)) {
                restored++;
              } else {
                failed++;
              }
            }
          }
        }
      } catch (RuntimeException e) {
        failed++;
        LOG.atWarn()
            .addKeyValue("event", "privacy.erasure-redo-failed")
            .addKeyValue("progress", progress.wireName())
            .setCause(e)
            .log("戻した後の消し直しに失敗した求めがあります。");
      }
    }
    return new Redone(erased, resumed, restored, failed);
  }

  /** 求めの記録は変えず、消す取引だけを行う（戻した後の消し直し）。 */
  private Result<ErasureOutcome> eraseOnly(Actor requester, String customerId) {
    var erased = eraseInStore(requester, customerId);
    if (erased instanceof Result.Refused<Integer> refused) {
      return Result.refused(refused.refusal().reason());
    }
    return Result.done(
        new ErasureOutcome(
            ErasureOutcome.Kind.COMPLETED, List.of(), ((Result.Done<Integer>) erased).value()));
  }

  /** 消す取引を行い、完了を書く。出荷前の確かめはやり直さない。 */
  private Result<ErasureOutcome> execute(Actor requester, String customerId, String requestId) {
    Result<Integer> erased;
    try {
      erased = eraseInStore(requester, customerId);
    } catch (RuntimeException e) {
      if (WaitFailures.causeOf(e) != null) {
        throw e;
      }
      LOG.atWarn()
          .addKeyValue("event", "privacy.erasure-failed")
          .addKeyValue("customerId", customerId)
          .setCause(e)
          .log("個人情報を消す取引が失敗しました。何も消えていません。続きが行います。");
      return Result.done(ErasureOutcome.of(ErasureOutcome.Kind.INTERRUPTED));
    }
    if (erased instanceof Result.Refused<Integer> refused) {
      return Result.refused(refused.refusal().reason());
    }
    probe.reached(Point.P5_COMMITTED);
    if (!write(requestId, customerId, ErasureProgress.COMPLETED, Optional.empty())) {
      return Result.done(ErasureOutcome.of(ErasureOutcome.Kind.INTERRUPTED));
    }
    var count = ((Result.Done<Integer>) erased).value();
    return Result.done(new ErasureOutcome(ErasureOutcome.Kind.COMPLETED, List.of(), count));
  }

  /** 消す取引（1 つ）。消した受注の件数を返す。 */
  private Result<Integer> eraseInStore(Actor requester, String customerId) {
    return store.transact(
        requester,
        () -> {
          store.limitWaits();
          var customer = store.anonymizeCustomer(customerId);
          if (customer instanceof Result.Refused<CustomerRecord> refused) {
            return Result.<Integer>refused(refused.refusal().reason());
          }
          var orders = store.anonymizeOrders(customerId);
          store.anonymizeEntries(orders, customerId);
          store.deleteDraft(customerId);
          probe.reached(Point.P4_IN_TRANSACTION);
          store.appendEntry(
              requester,
              new NewEntry(
                  COMPLETED_KIND,
                  TARGET_KIND,
                  customerId,
                  null,
                  customerId,
                  "個人情報を消した（受注 " + orders.size() + " 件）",
                  null));
          return Result.done(orders.size());
        });
  }

  private boolean isTooMany(String customerId) {
    return ErasureRules.check(customerId, store.countOrders(customerId))
        == ErasureRules.Check.TOO_MANY_ORDERS;
  }

  /** 求めの記録に書く。書けなければ false。 */
  private boolean write(
      String requestId, String customerId, ErasureProgress progress, Optional<String> reason) {
    var at = clock.instant();
    try {
      ledger.write(requestId, customerId, progress, LocalDate.ofInstant(at, JAPAN), at, reason);
      return true;
    } catch (LedgerWriteException e) {
      LOG.atWarn()
          .addKeyValue("event", "ledger.write-failed")
          .addKeyValue("progress", progress.wireName())
          .log("求めの記録に書けませんでした。");
      return false;
    }
  }

  /** 求めの手順の「今」。テストが時刻を確かめるために使う。 */
  Instant now() {
    return clock.instant();
  }
}
