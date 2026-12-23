package com.bouquet.ordering.internal;

import com.bouquet.accounts.parts.CustomerContact;
import com.bouquet.accounts.parts.CustomerContacts;
import com.bouquet.accounts.parts.Operator;
import com.bouquet.catalog.BouquetSnapshot;
import com.bouquet.catalog.SaleStatus;
import com.bouquet.catalog.parts.BouquetForOrder;
import com.bouquet.catalog.parts.CatalogParts;
import com.bouquet.ordering.screen.OrderDraft;
import com.bouquet.ordering.screen.OrderEntry;
import com.bouquet.ordering.screen.OrderNumber;
import com.bouquet.ordering.screen.OrderStatus;
import com.bouquet.ordering.screen.PlacedOrder;
import com.bouquet.shared.DeliveryWindow;
import com.bouquet.shared.EventLog;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.Limits;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * WEB の注文の確定です（BR18.2、BR18.3）。決まった順に確かめ直してから、受注を作ります。
 *
 * <p>順番は、1 操作者（呼ぶ側が先に確かめる）、2 同じ番号の受注、3 入力、4 確定用の番号、5 花束を読む、6 販売停止、7 届け日の範囲、8
 * 書き込みです。最初に当てはまった断りで止めます。
 */
final class OrderPlacement {

  private final CatalogParts catalog;
  private final CustomerContacts customerContacts;
  private final OrderSubmissionStore submissions;
  private final OrderWrites writes;

  OrderPlacement(
      CatalogParts catalog,
      CustomerContacts customerContacts,
      OrderSubmissionStore submissions,
      OrderWrites writes) {
    this.catalog = catalog;
    this.customerContacts = customerContacts;
    this.submissions = submissions;
    this.writes = writes;
  }

  Result<PlacedOrder> place(
      Operator customer, String submissionKey, OrderEntry entry, OffsetDateTime now) {
    if (submissionKey == null || InputCheck.hasBrokenCharacter(submissionKey)) {
      return notIssued();
    }
    Optional<OrderWrites.SubmittedOrder> existing = writes.findBySubmissionKey(submissionKey);
    if (existing.isPresent()) {
      return replay(customer, existing.get());
    }
    return OrderInputCheck.draft(entry)
        .then(draft ->
            issuedTo(customer, submissionKey, now).then(key -> create(customer, key, draft, now)));
  }

  /** 2 回目以降は、内容を見ずに、最初の注文番号を返します。本人の注文でなければ、発行していない番号と同じに断ります（BR18.2）。 */
  private static Result<PlacedOrder> replay(
      Operator customer, OrderWrites.SubmittedOrder existing) {
    if (!OrderReads.isOwn(existing.customerId(), existing.channel(), customer)) {
      return notIssued();
    }
    return Result.ok(new PlacedOrder(new OrderNumber(existing.orderNumber()), false));
  }

  /** 発行していない番号と、ほかの人に発行した番号と、24 時間を過ぎた番号は、区別せずに断ります（BR18.1）。 */
  private Result<String> issuedTo(Operator customer, String submissionKey, OffsetDateTime now) {
    return submissions
        .find(submissionKey)
        .filter(issued ->
            issued.operatorKind() == customer.kind()
                && issued.operatorId() == customer.id()
                && !issued.issuedAt().plusHours(Limits.SUBMISSION_KEY_HOURS).isBefore(now))
        .map(issued -> Result.ok(issued.submissionKey()))
        .orElseGet(OrderPlacement::notIssued);
  }

  private Result<PlacedOrder> create(
      Operator customer, String submissionKey, OrderDraft draft, OffsetDateTime now) {
    return catalog
        .bouquetForOrder(draft.bouquetId(), now.toLocalDate())
        .then(OrderPlacement::refusedIfStopped)
        .then(found -> withinWindow(found, draft, now.toLocalDate()))
        .then(found -> contactOf(customer, found, submissionKey, draft, now))
        .map(order -> writes.place(order))
        .map(placed -> new PlacedOrder(new OrderNumber(placed.orderNumber()), placed.created()));
  }

  private Result<CustomerOrder> contactOf(
      Operator customer,
      BouquetForOrder found,
      String submissionKey,
      OrderDraft draft,
      OffsetDateTime now) {
    return customerContacts
        .contactOf(customer)
        .map(contact -> orderOf(customer, contact, found.bouquet(), submissionKey, draft, now));
  }

  /** 受注に写すために読んだ内容そのもので、販売停止かどうかを見ます。理由のほかは返しません（BR15.2、NFR5.19）。 */
  private static Result<BouquetForOrder> refusedIfStopped(BouquetForOrder found) {
    return found.bouquet().saleStatus() == SaleStatus.STOPPED
        ? Result.refused(RefusalReason.BOUQUET_STOPPED)
        : Result.ok(found);
  }

  /** 確定の時点で、届け日の範囲を確かめ直します。範囲が空なら、どの日も断ります（BR17.5）。 */
  private static Result<BouquetForOrder> withinWindow(
      BouquetForOrder found, OrderDraft draft, LocalDate today) {
    DeliveryWindow window = DeliveryWindow.of(found.materialsArriveOn(), today);
    Optional<FieldError> error = window.check("deliveryDate", draft.deliveryDate());
    if (error.isEmpty()) {
      return Result.ok(found);
    }
    if (window.isEmpty()) {
      EventLog.emptyWindow(draft.bouquetId());
    }
    return Result.invalid(List.of(error.get()));
  }

  private static <T> Result<T> notIssued() {
    return Result.invalid(List.of(new FieldError("submissionKey", FieldReason.FORMAT)));
  }

  /** 花束と注文した人の情報を写して、受注を作ります（BR4.5、BR4.6）。 */
  private static CustomerOrder orderOf(
      Operator customer,
      CustomerContact contact,
      BouquetSnapshot bouquet,
      String submissionKey,
      OrderDraft draft,
      OffsetDateTime receivedAt) {
    return new CustomerOrder(
        null,
        OrderChannel.WEB,
        OrderStatus.ACCEPTED,
        receivedAt,
        submissionKey,
        customer.id(),
        contact.name(),
        contact.phone(),
        bouquet.bouquetId(),
        bouquet.name(),
        bouquet.price(),
        bouquet.composition().stream()
            .map(component ->
                new CustomerOrderComponent(
                    component.itemId(), component.itemName(), component.quantity()))
            .toList(),
        draft.deliveryDate(),
        draft.deliveryDate().minusDays(1),
        draft.recipient().name(),
        draft.recipient().address(),
        draft.recipient().phone(),
        draft.message());
  }
}
