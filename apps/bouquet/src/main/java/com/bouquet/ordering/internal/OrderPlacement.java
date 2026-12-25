package com.bouquet.ordering.internal;

import com.bouquet.accounts.parts.Operator;
import com.bouquet.catalog.BouquetSnapshot;
import com.bouquet.catalog.SaleStatus;
import com.bouquet.catalog.parts.BouquetForOrder;
import com.bouquet.catalog.parts.CatalogParts;
import com.bouquet.ordering.internal.OrderIntake.Checked;
import com.bouquet.ordering.internal.OrderIntake.Orderer;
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
 * 注文の確定です（BR18.2、BR18.3、BR38）。WEB の注文と電話注文で共有し、決まった順に確かめ直してから、受注を作ります。入口ごとに変わる部分は {@link
 * OrderIntake} に任せます。
 *
 * <p>順番は、1 操作者（呼ぶ側が先に確かめる）、2 同じ番号の受注、3 入力、4 確定用の番号、5 花束を読む、6 販売停止、7 届け日の範囲、8
 * 書き込みです。最初に当てはまった断りで止めます。
 */
final class OrderPlacement {

  private final CatalogParts catalog;
  private final OrderSubmissionStore submissions;
  private final OrderWrites writes;

  OrderPlacement(CatalogParts catalog, OrderSubmissionStore submissions, OrderWrites writes) {
    this.catalog = catalog;
    this.submissions = submissions;
    this.writes = writes;
  }

  Result<PlacedOrder> place(
      OrderIntake intake,
      Operator operator,
      String submissionKey,
      OrderEntry entry,
      OffsetDateTime now) {
    if (submissionKey == null || InputCheck.hasBrokenCharacter(submissionKey)) {
      return notIssued();
    }
    Optional<OrderWrites.SubmittedOrder> existing = writes.findBySubmissionKey(submissionKey);
    if (existing.isPresent()) {
      return replay(intake, operator, existing.get());
    }
    return intake
        .check(entry)
        .then(checked ->
            issuedTo(operator, submissionKey, now)
                .then(key -> create(intake, operator, key, checked, now)));
  }

  /** 2 回目以降は、内容を見ずに、最初の注文番号を返します。本人の注文でなければ、発行していない番号と同じに断ります（BR18.2）。 */
  private static Result<PlacedOrder> replay(
      OrderIntake intake, Operator operator, OrderWrites.SubmittedOrder existing) {
    if (!intake.mayReplay(existing, operator)) {
      return notIssued();
    }
    return Result.ok(new PlacedOrder(new OrderNumber(existing.orderNumber()), false));
  }

  /** 発行していない番号と、ほかの人に発行した番号と、24 時間を過ぎた番号は、区別せずに断ります（BR18.1）。 */
  private Result<String> issuedTo(Operator operator, String submissionKey, OffsetDateTime now) {
    return submissions
        .find(submissionKey)
        .filter(issued ->
            issued.operatorKind() == operator.kind()
                && issued.operatorId() == operator.id()
                && !issued.issuedAt().plusHours(Limits.SUBMISSION_KEY_HOURS).isBefore(now))
        .map(issued -> Result.ok(issued.submissionKey()))
        .orElseGet(OrderPlacement::notIssued);
  }

  private Result<PlacedOrder> create(
      OrderIntake intake,
      Operator operator,
      String submissionKey,
      Checked checked,
      OffsetDateTime now) {
    OrderDraft draft = checked.draft();
    return catalog
        .bouquetForOrder(draft.bouquetId(), now.toLocalDate())
        .then(OrderPlacement::refusedIfStopped)
        .then(found -> withinWindow(found, draft, now.toLocalDate()))
        .then(found ->
            intake
                .ordererOf(operator, checked)
                .map(orderer ->
                    orderOf(intake, operator, orderer, found.bouquet(), submissionKey, draft, now)))
        .map(order -> writes.place(order))
        .map(placed -> new PlacedOrder(new OrderNumber(placed.orderNumber()), placed.created()));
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
      OrderIntake intake,
      Operator operator,
      Orderer orderer,
      BouquetSnapshot bouquet,
      String submissionKey,
      OrderDraft draft,
      OffsetDateTime receivedAt) {
    return new CustomerOrder(
        null,
        intake.channel(),
        OrderStatus.ACCEPTED,
        receivedAt,
        submissionKey,
        intake.customerIdOf(operator),
        orderer.name(),
        orderer.phone(),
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
