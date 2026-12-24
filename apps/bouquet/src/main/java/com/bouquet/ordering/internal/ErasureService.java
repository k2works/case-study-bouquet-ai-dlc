package com.bouquet.ordering.internal;

import com.bouquet.accounts.parts.CustomerErasing;
import com.bouquet.ordering.parts.ErasedCustomer;
import com.bouquet.ordering.parts.ErasureTarget;
import com.bouquet.ordering.parts.PersonalDataErasure;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.JapanClock;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 個人情報の消去です（BR33）。操作ごとに 1 つの取引で、途中で例外が出れば、すべて元に戻ります（NFR8.59）。
 *
 * <p>先に会員の行をロックしてから、受注を数えて消すので、同時に受け付けた受注も、消す対象に入ります（NFR8.62）。
 */
@Service
class ErasureService implements PersonalDataErasure {

  private final CustomerErasing customers;
  private final ErasureStore store;
  private final JapanClock clock;
  private final TransactionTemplate transaction;

  ErasureService(
      CustomerErasing customers,
      ErasureStore store,
      JapanClock clock,
      TransactionTemplate transaction) {
    this.customers = customers;
    this.store = store;
    this.clock = clock;
    this.transaction = transaction;
  }

  @Override
  public Result<ErasedCustomer> eraseCustomer(String email) {
    LocalDate today = clock.now().toLocalDate();
    return inTransaction(() -> erased(email, today));
  }

  /** 成功のときだけ保存します。断りでも、何も変えずに戻します。 */
  private <T> Result<T> inTransaction(Supplier<Result<T>> operation) {
    return transaction.execute(status -> {
      Result<T> result = operation.get();
      if (!(result instanceof Result.Ok<T>)) {
        status.setRollbackOnly();
      }
      return result;
    });
  }

  private Result<ErasedCustomer> erased(String email, LocalDate today) {
    Optional<Long> customerId = customers.lock(email);
    if (customerId.isEmpty()) {
      return Result.refused(RefusalReason.NOT_FOUND);
    }
    List<Long> open = store.openOrdersOf(customerId.get(), today);
    if (!open.isEmpty()) {
      return openOrderExists(open);
    }
    List<Long> numbers = store.eraseOrdersOf(customerId.get());
    customers.erase(customerId.get());
    return Result.ok(new ErasedCustomer(customerId.get(), numbers));
  }

  @Override
  public Result<Long> eraseOrder(long orderNumber, ErasureTarget target) {
    LocalDate today = clock.now().toLocalDate();
    return inTransaction(() -> erasedOrder(orderNumber, target, today));
  }

  @Override
  public Result<List<String>> remaining(
      List<Long> orderNumbers, Long customerId, ErasureTarget target) {
    ErasureTarget effective = customerId == null ? target : ErasureTarget.BOTH;
    if (effective == null || (orderNumbers.isEmpty() && customerId == null)) {
      return Result.invalid(List.of(new FieldError("target", FieldReason.EMPTY)));
    }
    List<String> places = new ArrayList<>();
    if (customerId != null) {
      places.addAll(customers.remaining(customerId));
    }
    List<ErasureStore.Remaining> found = store.remainingOf(orderNumbers, customerId);
    Set<Long> foundNumbers =
        found.stream().map(ErasureStore.Remaining::orderNumber).collect(Collectors.toSet());
    orderNumbers.stream()
        .filter(number -> !foundNumbers.contains(number))
        .forEach(number -> places.add("受注 " + number + " がない"));
    found.forEach(order -> places.addAll(placesOf(order, effective)));
    return Result.ok(places);
  }

  private Result<Long> erasedOrder(long orderNumber, ErasureTarget target, LocalDate today) {
    Optional<ErasureStore.OrderRow> order = store.lockOrder(orderNumber);
    if (order.isEmpty()) {
      return Result.refused(RefusalReason.NOT_FOUND);
    }
    if (target != ErasureTarget.RECIPIENT && "WEB".equals(order.get().channel())) {
      // 会員の注文の注文者は、会員の個人情報の消去で消す
      return Result.invalid(List.of(new FieldError("target", FieldReason.FORMAT)));
    }
    if (order.get().isOpen(today)) {
      return openOrderExists(List.of(orderNumber));
    }
    store.eraseOrder(orderNumber, target);
    return Result.ok(orderNumber);
  }

  private static List<String> placesOf(ErasureStore.Remaining order, ErasureTarget target) {
    String label = "受注 " + order.orderNumber();
    List<String> places = new ArrayList<>();
    if (target != ErasureTarget.RECIPIENT) {
      addIf(places, order.ordererName(), label + " の注文者の氏名");
      addIf(places, order.ordererPhone(), label + " の注文者の電話番号");
    }
    if (target != ErasureTarget.ORDERER) {
      addIf(places, order.recipientName(), label + " の届け先の氏名");
      addIf(places, order.recipientAddress(), label + " の届け先の住所");
      addIf(places, order.recipientPhone(), label + " の届け先の電話番号");
      addIf(places, order.message(), label + " のメッセージ");
    }
    return places;
  }

  private static void addIf(List<String> places, boolean remains, String place) {
    if (remains) {
      places.add(place);
    }
  }

  static <T> Result<T> openOrderExists(List<Long> numbers) {
    String detail = numbers.stream().map(String::valueOf).collect(Collectors.joining(","));
    return new Result.Refused<>(RefusalReason.OPEN_ORDER_EXISTS, List.of(), detail);
  }
}
