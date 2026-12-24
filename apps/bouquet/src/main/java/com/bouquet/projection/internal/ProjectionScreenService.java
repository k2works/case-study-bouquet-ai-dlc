package com.bouquet.projection.internal;

import com.bouquet.accounts.parts.Operator;
import com.bouquet.accounts.parts.OperatorCheck;
import com.bouquet.accounts.parts.Requirement;
import com.bouquet.catalog.parts.CatalogParts;
import com.bouquet.catalog.parts.OrderingTerms;
import com.bouquet.catalog.parts.UsablePeriod;
import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.catalog.screen.ItemView;
import com.bouquet.inventory.parts.ArrivalQuantity;
import com.bouquet.inventory.parts.InventoryParts;
import com.bouquet.inventory.parts.LotQuantity;
import com.bouquet.inventory.parts.StockReading;
import com.bouquet.ordering.parts.OrderingParts;
import com.bouquet.ordering.parts.OutboundDay;
import com.bouquet.projection.screen.ItemChoice;
import com.bouquet.projection.screen.ProjectionPage;
import com.bouquet.projection.screen.ProjectionPage.PageState;
import com.bouquet.projection.screen.ProjectionScreen;
import com.bouquet.projection.screen.ProjectionView;
import com.bouquet.shared.Entrance;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.JapanClock;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;

/**
 * 在庫推移を開く決まりです（BR28、BR29）。
 *
 * <p>操作者の確認だけを 1 つの保存の段にして接続を放し、C3、C6、C5 の読み取りは取引の外で行います。1 回の操作が同時に握る接続は 1 本までです（NFR8.53）。
 */
@Service
class ProjectionScreenService implements ProjectionScreen {

  private static final String OPEN = "projection.open";

  private final Entrance entrance;
  private final OperatorCheck operatorCheck;
  private final CatalogScreen items;
  private final CatalogParts catalog;
  private final InventoryParts inventory;
  private final OrderingParts ordering;
  private final JapanClock clock;

  ProjectionScreenService(
      Entrance entrance,
      OperatorCheck operatorCheck,
      CatalogScreen items,
      CatalogParts catalog,
      InventoryParts inventory,
      OrderingParts ordering,
      JapanClock clock) {
    this.entrance = entrance;
    this.operatorCheck = operatorCheck;
    this.items = items;
    this.catalog = catalog;
    this.inventory = inventory;
    this.ordering = ordering;
    this.clock = clock;
  }

  @Override
  public Result<ProjectionPage> open(SessionToken token, String itemId) {
    return entrance.runInSteps(
        OPEN,
        steps ->
            steps
                .<Result<Operator>>save(() ->
                    operatorCheck.check(token, Requirement.staff(Role.PURCHASER, Role.ORDER_CLERK)))
                .then(operator -> read(token, operator, itemId)),
        Entrance::alwaysFault);
  }

  private Result<ProjectionPage> read(SessionToken token, Operator operator, String itemId) {
    LocalDate today = clock.now().toLocalDate();
    boolean canEnterStock = operator.roles().contains(Role.PURCHASER);
    return items
        .items(token)
        .then(list -> {
          if (list.isEmpty() && itemId == null) {
            return Result.ok(
                new ProjectionPage(List.of(), PageState.NO_ITEMS, null, canEnterStock));
          }
          return chosen(list, itemId)
              .then(id ->
                  view(id, today)
                      .map(page ->
                          new ProjectionPage(
                              choices(list, id), page.state(), page.view(), canEnterStock)));
        });
  }

  /** 選んだ単品の番号です。指定がなければ先頭、一覧にない番号は NOT_FOUND です（BR29.3）。 */
  private static Result<Long> chosen(List<ItemView> list, String itemId) {
    if (itemId == null || itemId.isBlank()) {
      return Result.ok(list.getFirst().itemId());
    }
    long id = new InputCheck().id("itemId", itemId);
    return list.stream().anyMatch(item -> item.itemId() == id)
        ? Result.ok(id)
        : Result.refused(RefusalReason.NOT_FOUND);
  }

  private static List<ItemChoice> choices(List<ItemView> list, long chosen) {
    return list.stream()
        .map(item -> new ItemChoice(item.itemId(), item.name(), item.itemId() == chosen))
        .toList();
  }

  /** 状態と表の内容です。 */
  private record Shown(PageState state, ProjectionView view) {}

  private Result<Shown> view(long itemId, LocalDate today) {
    return catalog
        .orderingTerms(itemId, today)
        .then(terms -> {
          LocalDate last = today.plusDays(StockCalculation.SHOWN_DAYS - 1L);
          StockReading stock = inventory.stockAndArrivals(itemId, last);
          if (stock.countedOn() == null || stock.countedOn().isAfter(today)) {
            return Result.ok(
                new Shown(PageState.NOT_COUNTED, ProjectionViews.notCounted(itemId, terms)));
          }
          return counted(itemId, terms, today, stock, last);
        });
  }

  private Result<Shown> counted(
      long itemId, OrderingTerms terms, LocalDate today, StockReading stock, LocalDate last) {
    List<OutboundDay> outbound = ordering.outbound(itemId, stock.countedOn(), last);
    List<LocalDate> dates =
        Stream.concat(
                stock.lots().stream().map(LotQuantity::arrivedOn),
                stock.arrivals().stream().map(ArrivalQuantity::arrivesOn))
            .distinct()
            .toList();
    return catalog
        .usableUntil(itemId, dates)
        .map(periods -> {
          Map<LocalDate, LocalDate> usable =
              periods.stream()
                  .collect(Collectors.toMap(UsablePeriod::arrivedOn, UsablePeriod::usableUntil));
          Projection projection = StockCalculation.project(inputOf(today, stock, usable, outbound));
          return new Shown(
              PageState.NORMAL,
              ProjectionViews.of(itemId, terms, today, stock.countedOn(), projection));
        });
  }

  /** 使える最後の日が、C3 から一部の入荷日で返らなかったときは、原因が分かる故障にします。 */
  static ProjectionInput inputOf(
      LocalDate today,
      StockReading stock,
      Map<LocalDate, LocalDate> usable,
      List<OutboundDay> outbound) {
    Function<LocalDate, LocalDate> usableOn =
        arrivedOn -> {
          LocalDate last = usable.get(arrivedOn);
          if (last == null) {
            throw new IllegalStateException("使える最後の日が返っていない入荷日があります：" + arrivedOn);
          }
          return last;
        };
    return new ProjectionInput(
        today,
        stock.countedOn(),
        stock.lots().stream()
            .map(lot -> new ProjectionInput.Lot(lot.quantity(), usableOn.apply(lot.arrivedOn())))
            .toList(),
        stock.arrivals().stream()
            .map(arrival ->
                new ProjectionInput.Arrival(
                    arrival.arrivesOn(), arrival.quantity(), usableOn.apply(arrival.arrivesOn())))
            .toList(),
        outbound.stream()
            .map(day -> new ProjectionInput.Outbound(day.shippingDate(), day.quantity()))
            .toList());
  }
}
