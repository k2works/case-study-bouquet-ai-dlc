package com.example.bouquet.ordering.application;

import com.example.bouquet.ordering.domain.Customer;
import com.example.bouquet.ordering.domain.DeliveryPeriod;
import com.example.bouquet.ordering.domain.ListedOrder;
import com.example.bouquet.ordering.domain.OfferedBouquet;
import com.example.bouquet.ordering.domain.Order;
import com.example.bouquet.ordering.domain.OrderNumber;
import com.example.bouquet.ordering.domain.OrderRepository;
import com.example.bouquet.ordering.domain.OrderRequest;
import com.example.bouquet.ordering.domain.Recipient;
import com.example.bouquet.ordering.domain.RequiredMaterial;
import com.example.bouquet.ordering.domain.ShippingDate;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.FieldError;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 注文を確かめ、確定する（CT4）。花材が足りるかは確かめない（BR4.7）。 */
@Service
public class Ordering {

  private final OrderRepository orders;
  private final ProductCatalog catalog;

  /** 受注の保存先と、花束の今の内容を尋ねる相手を受け取る。 */
  public Ordering(OrderRepository orders, ProductCatalog catalog) {
    this.orders = orders;
    this.catalog = catalog;
  }

  /** 選べる届け日を返す（BR3.2）。 */
  public DeliveryRange getDeliveryRange(OffsetDateTime now) {
    return rangeOf(periodAt(now));
  }

  /** 注文の内容を確かめる。何も保存しない。 */
  public OrderCheckResult checkOrder(OrderInput input, OffsetDateTime now) {
    OrderRequest request = requestOf(input);
    List<FieldError> errors = request.errors(periodAt(now));
    if (!errors.isEmpty()) {
      return new OrderCheckResult.InvalidInput(errors);
    }
    LocalDate deliveryDate = request.deliveryDate().orElseThrow();
    return currentQuote(request.bouquetId())
        .<OrderCheckResult>map(
            quote -> new OrderCheckResult.Ok(quote, deliveryDate, ShippingDate.of(deliveryDate)))
        .orElseGet(OrderCheckResult.NotOrderable::new);
  }

  /**
   * 注文を確定する。送り直しの確かめから保存までを、ひとまとまりで行う（BR4.6）。
   *
   * <p>最初に番号の行を押さえるので、ほぼ同時に届いた同じ注文は、先の受注ができるのを待ってから、それを見つける（RD2）。
   */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public PlacementResult placeOrder(
      OrderInput input,
      Quote quote,
      String submissionKey,
      OrderChannel channel,
      OffsetDateTime now) {
    OrderRequest request = requestOf(input);
    OrderNumber last = orders.lockLastNumber();
    Optional<Order> accepted = orders.findBySubmissionKey(submissionKey);
    if (accepted.isPresent()) {
      return placed(accepted.get(), !request.hasSameContentsAs(accepted.get()));
    }
    DeliveryPeriod period = periodAt(now);
    List<FieldError> missing = request.missingFields();
    if (!missing.isEmpty()) {
      return new PlacementResult.InvalidInput(missing);
    }
    if (request.isOutOf(period)) {
      return new PlacementResult.DeliveryDateOutOfRange(rangeOf(period));
    }
    Optional<Quote> current = currentQuote(request.bouquetId());
    if (current.isEmpty()) {
      return new PlacementResult.NotOrderable();
    }
    OfferedBouquet bouquet = bouquetOf(request, current.get());
    if (!bouquet.hasSameTermsAs(bouquetOf(request, quote))) {
      return new PlacementResult.QuoteChanged(quote, current.get());
    }
    Order order =
        new Order(
            last.next(),
            submissionKey,
            channel.code(),
            now,
            request.deliveryDate().orElseThrow(),
            bouquet,
            request.recipient(),
            request.message(),
            request.customer());
    orders.add(order);
    return placed(order, false);
  }

  /** 範囲に当てはまる受注を、決まった順に並べて返す（CT5、BR5.1）。 */
  public OrderList listOrders(OrderScope scope, OffsetDateTime now) {
    List<ListedOrder> found =
        switch (scope) {
          case UPCOMING -> orders.findShippingFrom(now.toLocalDate());
        };
    return new OrderList(found.stream().map(OrderSummary::of).toList(), found.size());
  }

  /** 両端の日を含めて、花材と出荷日ごとの出庫予定を返す。出庫のない組は入れない（CT6、BR5.2）。 */
  public List<Demand> getDemand(LocalDate from, LocalDate to) {
    return orders.sumDemand(from, to).stream().map(Demand::of).toList();
  }

  /** 「出す」の花束の、今の名前、価格、構成。注文できなければ空。 */
  private Optional<Quote> currentQuote(String bouquetId) {
    return catalog.getBouquet(bouquetId).filter(BouquetView::listed).map(this::quoteOf);
  }

  private Quote quoteOf(BouquetView bouquet) {
    Map<String, String> names =
        catalog.listMaterials().stream()
            .collect(Collectors.toMap(MaterialView::materialId, MaterialView::name));
    return new Quote(
        bouquet.name(),
        bouquet.price(),
        bouquet.recipe().stream()
            .map(line ->
                new Quote.Material(
                    line.materialId(), names.get(line.materialId()), line.quantity()))
            .toList());
  }

  private static OfferedBouquet bouquetOf(OrderRequest request, Quote quote) {
    return new OfferedBouquet(
        request.bouquetId(),
        quote.bouquetName(),
        quote.price(),
        quote.materials().stream()
            .map(material -> new RequiredMaterial(material.materialId(), material.quantity()))
            .toList());
  }

  private static OrderRequest requestOf(OrderInput input) {
    return OrderRequest.of(
        input.bouquetId(),
        input.deliveryDate(),
        new Recipient(
            input.recipient().name(), input.recipient().address(), input.recipient().phone()),
        input.message(),
        new Customer(input.customer().name(), input.customer().phone(), input.customer().email()));
  }

  private static DeliveryPeriod periodAt(OffsetDateTime now) {
    return DeliveryPeriod.orderedOn(now.toLocalDate());
  }

  private static DeliveryRange rangeOf(DeliveryPeriod period) {
    return new DeliveryRange(period.first(), period.last());
  }

  private static PlacementResult placed(Order order, boolean differsFromAccepted) {
    return new PlacementResult.Placed(
        order.number().text(), order.bouquet().name(), order.deliveryDate(), differsFromAccepted);
  }
}
