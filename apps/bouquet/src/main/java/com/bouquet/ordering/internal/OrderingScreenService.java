package com.bouquet.ordering.internal;

import com.bouquet.accounts.parts.CustomerContacts;
import com.bouquet.accounts.parts.Operator;
import com.bouquet.accounts.parts.OperatorCheck;
import com.bouquet.accounts.parts.Requirement;
import com.bouquet.catalog.SaleStatus;
import com.bouquet.catalog.parts.BouquetForOrder;
import com.bouquet.catalog.parts.CatalogParts;
import com.bouquet.ordering.screen.OrderDetail;
import com.bouquet.ordering.screen.OrderDraft;
import com.bouquet.ordering.screen.OrderEntry;
import com.bouquet.ordering.screen.OrderListFilter;
import com.bouquet.ordering.screen.OrderListPage;
import com.bouquet.ordering.screen.OrderNumber;
import com.bouquet.ordering.screen.OrderingScreen;
import com.bouquet.ordering.screen.OwnOrder;
import com.bouquet.ordering.screen.PhoneOrderEntry;
import com.bouquet.ordering.screen.PlacedOrder;
import com.bouquet.ordering.screen.SubmissionKey;
import com.bouquet.shared.DeliveryWindow;
import com.bouquet.shared.Entrance;
import com.bouquet.shared.EventLog;
import com.bouquet.shared.JapanClock;
import com.bouquet.shared.Limits;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.shared.UnguessableValue;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Service;

/** 注文の確定、受注を読む決まり、取り消しの入口です（BR17〜BR23）。 */
@Service
class OrderingScreenService implements OrderingScreen {

  private final Entrance entrance;
  private final OperatorCheck operatorCheck;
  private final CatalogParts catalog;
  private final OrderSubmissionStore submissions;
  private final JapanClock clock;
  private final OrderReads reads;
  private final OrderPlacement placement;
  private final OrderIntake webIntake;
  private final OrderCancellation cancellation;
  private final OrderListing listing;

  OrderingScreenService(
      Entrance entrance,
      OperatorCheck operatorCheck,
      CustomerContacts customerContacts,
      CatalogParts catalog,
      OrderWrites writes,
      OrderQueries queries,
      OrderSubmissionStore submissions,
      JapanClock clock) {
    this.entrance = entrance;
    this.operatorCheck = operatorCheck;
    this.catalog = catalog;
    this.submissions = submissions;
    this.clock = clock;
    this.reads = new OrderReads(queries);
    this.placement = new OrderPlacement(catalog, submissions, writes);
    this.webIntake = new WebIntake(customerContacts);
    this.cancellation = new OrderCancellation(writes, reads);
    this.listing = new OrderListing(queries);
  }

  @Override
  public Result<DeliveryWindow> deliveryWindow(SessionToken token, long bouquetId) {
    return entrance.run(
        "ordering.deliveryWindow",
        () -> customer(token),
        customer -> {
          LocalDate today = clock.now().toLocalDate();
          return bouquetFor(bouquetId, today)
              .then(found ->
                  found.bouquet().saleStatus() == SaleStatus.STOPPED
                      ? Result.refused(RefusalReason.NOT_FOUND)
                      : Result.ok(windowOf(found, today)));
        });
  }

  @Override
  public Result<OrderDraft> checkInput(SessionToken token, OrderEntry entry) {
    return entrance.run(
        "ordering.checkInput",
        () -> customer(token),
        customer -> {
          LocalDate today = clock.now().toLocalDate();
          return OrderInputCheck.draft(entry, bouquetId -> windowForInput(bouquetId, today));
        });
  }

  @Override
  public Result<SubmissionKey> issueSubmissionKey(SessionToken token) {
    AtomicInteger purged = new AtomicInteger();
    Result<SubmissionKey> result =
        entrance.run(
            "ordering.issueSubmissionKey",
            () -> customer(token),
            customer -> Result.ok(issueKeyTo(customer, purged)));
    if (purged.get() > 0 && result instanceof Result.Ok<SubmissionKey>) {
      EventLog.submissionsPurged(purged.get());
    }
    return result;
  }

  @Override
  public Result<PlacedOrder> placeWebOrder(
      SessionToken token, String submissionKey, OrderEntry entry) {
    AtomicReference<Operator> who = new AtomicReference<>();
    Result<PlacedOrder> result =
        entrance.run(
            "ordering.placeWebOrder",
            () -> customer(token),
            customer -> {
              who.set(customer);
              return placement.place(webIntake, customer, submissionKey, entry, clock.now());
            });
    if (result instanceof Result.Ok<PlacedOrder>(PlacedOrder placed)) {
      logPlaced(who.get(), OrderChannel.WEB, placed);
    }
    return result;
  }

  @Override
  public Result<SubmissionKey> issuePhoneSubmissionKey(SessionToken token) {
    AtomicInteger purged = new AtomicInteger();
    Result<SubmissionKey> result =
        entrance.run(
            "ordering.issuePhoneSubmissionKey",
            () -> clerk(token),
            clerk -> Result.ok(issueKeyTo(clerk, purged)));
    if (purged.get() > 0 && result instanceof Result.Ok<SubmissionKey>) {
      EventLog.submissionsPurged(purged.get());
    }
    return result;
  }

  @Override
  public Result<PlacedOrder> placePhoneOrder(
      SessionToken token, String submissionKey, PhoneOrderEntry entry) {
    AtomicReference<Operator> who = new AtomicReference<>();
    Result<PlacedOrder> result =
        entrance.run(
            "ordering.placePhoneOrder",
            () -> clerk(token),
            clerk -> {
              who.set(clerk);
              return placement.place(
                  new PhoneIntake(entry.ordererName(), entry.ordererPhone()),
                  clerk,
                  submissionKey,
                  entry.order(),
                  clock.now());
            });
    if (result instanceof Result.Ok<PlacedOrder>(PlacedOrder placed)) {
      logPlaced(who.get(), OrderChannel.PHONE, placed);
    }
    return result;
  }

  @Override
  public Result<OwnOrder> ownOrder(SessionToken token, OrderNumber orderNumber) {
    return entrance.run(
        "ordering.ownOrder",
        () -> customer(token),
        customer -> reads.ownOrder(customer, orderNumber));
  }

  @Override
  public Result<OrderListPage> orders(SessionToken token, OrderListFilter filter) {
    return entrance.run("ordering.orders", () -> clerk(token), clerk -> listing.page(filter));
  }

  @Override
  public Result<OrderDetail> orderDetail(SessionToken token, OrderNumber orderNumber) {
    return entrance.run(
        "ordering.orderDetail",
        () -> clerk(token),
        clerk -> reads.detail(orderNumber, clock.now().toLocalDate()));
  }

  @Override
  public Result<OrderDetail> cancelOrder(SessionToken token, OrderNumber orderNumber) {
    AtomicReference<Operator> who = new AtomicReference<>();
    Result<OrderDetail> result =
        entrance.run(
            "ordering.cancelOrder",
            () -> clerk(token),
            clerk -> {
              who.set(clerk);
              return cancellation.cancel(clerk, orderNumber, clock.now());
            });
    if (result instanceof Result.Ok<OrderDetail>) {
      EventLog.orderCancelled(orderNumber.value(), who.get().id());
    }
    return result;
  }

  private Result<Operator> customer(SessionToken token) {
    return operatorCheck.check(token, Requirement.customer());
  }

  private Result<Operator> clerk(SessionToken token) {
    return operatorCheck.check(token, Requirement.staff(Role.ORDER_CLERK));
  }

  /** 新しい番号を発行する前に、24 時間を過ぎた記録を消します（BR18.1）。 */
  private SubmissionKey issueKeyTo(Operator operator, AtomicInteger purged) {
    OffsetDateTime now = clock.now();
    purged.set(submissions.purgeIssuedBefore(now.minusHours(Limits.SUBMISSION_KEY_HOURS)));
    SubmissionKey key = new SubmissionKey(UnguessableValue.next());
    submissions.add(new OrderSubmission(key.value(), operator.kind(), operator.id(), now));
    return key;
  }

  private Result<BouquetForOrder> bouquetFor(long bouquetId, LocalDate today) {
    return catalog.bouquetForOrder(bouquetId, today);
  }

  /** 入力の検査で使う範囲です。範囲が空なら、断る前提なので、その印を残します（NFR10.17）。 */
  private Result<DeliveryWindow> windowForInput(long bouquetId, LocalDate today) {
    return bouquetFor(bouquetId, today)
        .map(found -> {
          DeliveryWindow window = windowOf(found, today);
          if (window.isEmpty()) {
            EventLog.emptyWindow(bouquetId);
          }
          return window;
        });
  }

  private static DeliveryWindow windowOf(BouquetForOrder found, LocalDate today) {
    return DeliveryWindow.of(found.materialsArriveOn(), today);
  }

  /** 受付方法が WEB の 2 回目の行は、今までの形のままです。電話の行にだけ、受付方法を付けます（NFR10.30）。 */
  private static void logPlaced(Operator operator, OrderChannel channel, PlacedOrder placed) {
    if (placed.created()) {
      EventLog.orderPlaced(placed.orderNumber().value(), channel, operator.kind(), operator.id());
    } else if (channel == OrderChannel.WEB) {
      EventLog.orderReplayed(placed.orderNumber().value());
    } else {
      EventLog.orderReplayed(placed.orderNumber().value(), channel);
    }
  }
}
