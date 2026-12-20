package com.bouquet.ordering.internal;

import com.bouquet.accounts.parts.CustomerContact;
import com.bouquet.accounts.parts.CustomerContacts;
import com.bouquet.accounts.parts.Operator;
import com.bouquet.accounts.parts.OperatorCheck;
import com.bouquet.accounts.parts.Requirement;
import com.bouquet.catalog.BouquetSnapshot;
import com.bouquet.catalog.SaleStatus;
import com.bouquet.catalog.parts.BouquetForOrder;
import com.bouquet.catalog.parts.CatalogParts;
import com.bouquet.ordering.screen.OrderDraft;
import com.bouquet.ordering.screen.OrderEntry;
import com.bouquet.ordering.screen.OrderListRow;
import com.bouquet.ordering.screen.OrderNumber;
import com.bouquet.ordering.screen.OrderStatus;
import com.bouquet.ordering.screen.OrderingScreen;
import com.bouquet.ordering.screen.OwnOrder;
import com.bouquet.ordering.screen.PlacedOrder;
import com.bouquet.ordering.screen.Recipient;
import com.bouquet.ordering.screen.SubmissionKey;
import com.bouquet.shared.Entrance;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.JapanClock;
import com.bouquet.shared.Limits;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.shared.UnguessableValue;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** 注文の確定と、受注を読む決まりです（BR4.3〜BR4.9、BR5.4）。 */
@Service
class OrderingScreenService implements OrderingScreen {

  private final Entrance entrance;
  private final OperatorCheck operatorCheck;
  private final CustomerContacts customerContacts;
  private final CatalogParts catalog;
  private final CustomerOrderRepository orders;
  private final OrderSubmissionStore submissions;
  private final JapanClock clock;

  OrderingScreenService(
      Entrance entrance,
      OperatorCheck operatorCheck,
      CustomerContacts customerContacts,
      CatalogParts catalog,
      CustomerOrderRepository orders,
      OrderSubmissionStore submissions,
      JapanClock clock) {
    this.entrance = entrance;
    this.operatorCheck = operatorCheck;
    this.customerContacts = customerContacts;
    this.catalog = catalog;
    this.orders = orders;
    this.submissions = submissions;
    this.clock = clock;
  }

  @Override
  public Result<OrderDraft> checkInput(SessionToken token, OrderEntry entry) {
    return entrance.run(
        "ordering.checkInput", () -> customer(token), customer -> checkedDraft(entry));
  }

  @Override
  public Result<SubmissionKey> issueSubmissionKey(SessionToken token) {
    return entrance.run(
        "ordering.issueSubmissionKey",
        () -> customer(token),
        customer -> Result.ok(issueKeyTo(customer)));
  }

  @Override
  public Result<PlacedOrder> placeWebOrder(
      SessionToken token, String submissionKey, OrderEntry entry) {
    return entrance.run(
        "ordering.placeWebOrder",
        () -> customer(token),
        customer ->
            checkedDraft(entry)
                .then(draft ->
                    issuedTo(customer, submissionKey).then(key -> place(customer, key, draft))));
  }

  @Override
  public Result<OwnOrder> ownOrder(SessionToken token, OrderNumber orderNumber) {
    return entrance.run(
        "ordering.ownOrder",
        () -> customer(token),
        customer ->
            orders
                .findById(orderNumber.value())
                .filter(order -> isOwn(order, customer))
                .map(order -> Result.ok(viewOf(order)))
                .orElseGet(() -> Result.refused(RefusalReason.NOT_FOUND)));
  }

  @Override
  public Result<List<OrderListRow>> orders(SessionToken token) {
    return entrance.run(
        "ordering.orders",
        () -> operatorCheck.check(token, Requirement.staff(Role.ORDER_CLERK)),
        clerk -> Result.ok(orders.findListRows()));
  }

  private Result<Operator> customer(SessionToken token) {
    return operatorCheck.check(token, Requirement.customer());
  }

  private static Result<OrderDraft> checkedDraft(OrderEntry entry) {
    InputCheck check = new InputCheck();
    long bouquetId = check.id("bouquetId", entry.bouquetId());
    LocalDate deliveryDate = check.date("deliveryDate", entry.deliveryDate());
    Recipient recipient =
        new Recipient(
            check.text("recipientName", entry.recipientName(), Limits.NAME_LENGTH),
            check.text("recipientAddress", entry.recipientAddress(), Limits.ADDRESS_LENGTH),
            check.text("recipientPhone", entry.recipientPhone(), Limits.PHONE_LENGTH));
    String message = check.optionalLongText("message", entry.message(), Limits.MESSAGE_LENGTH);
    return check.resultOf(() -> new OrderDraft(bouquetId, deliveryDate, recipient, message));
  }

  private SubmissionKey issueKeyTo(Operator customer) {
    SubmissionKey key = new SubmissionKey(UnguessableValue.next());
    submissions.add(new OrderSubmission(key.value(), customer.kind(), customer.id(), clock.now()));
    return key;
  }

  /** 発行していない番号と、ほかの人に発行した番号は、区別せずに断ります（BR4.4）。 */
  private Result<String> issuedTo(Operator customer, String submissionKey) {
    return Optional.ofNullable(submissionKey)
        .filter(key -> !InputCheck.hasBrokenCharacter(key))
        .flatMap(submissions::find)
        .filter(issued ->
            issued.operatorKind() == customer.kind() && issued.operatorId() == customer.id())
        .map(issued -> Result.ok(issued.submissionKey()))
        .orElseGet(
            () -> Result.invalid(List.of(new FieldError("submissionKey", FieldReason.FORMAT))));
  }

  private Result<PlacedOrder> place(Operator customer, String submissionKey, OrderDraft draft) {
    OffsetDateTime now = clock.now();
    return catalog
        .bouquetForOrder(draft.bouquetId(), now.toLocalDate())
        .then(OrderingScreenService::refusedIfStopped)
        .then(found ->
            customerContacts
                .contactOf(customer)
                .map(contact ->
                    orderOf(customer, contact, found.bouquet(), submissionKey, draft, now)))
        .map(orders::save)
        .map(saved -> new PlacedOrder(new OrderNumber(saved.orderNumber()), true));
  }

  /** 受注に写すために読んだ内容そのもので、販売停止かどうかを見ます。理由のほかは返しません（BR15.2、NFR5.19）。 */
  private static Result<BouquetForOrder> refusedIfStopped(BouquetForOrder found) {
    return found.bouquet().saleStatus() == SaleStatus.STOPPED
        ? Result.refused(RefusalReason.BOUQUET_STOPPED)
        : Result.ok(found);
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

  private static boolean isOwn(CustomerOrder order, Operator customer) {
    return order.customerId() != null && order.customerId() == customer.id();
  }

  private static OwnOrder viewOf(CustomerOrder order) {
    return new OwnOrder(
        new OrderNumber(order.orderNumber()),
        order.bouquetName(),
        order.price(),
        order.deliveryDate(),
        new Recipient(order.recipientName(), order.recipientAddress(), order.recipientPhone()),
        order.message());
  }
}
