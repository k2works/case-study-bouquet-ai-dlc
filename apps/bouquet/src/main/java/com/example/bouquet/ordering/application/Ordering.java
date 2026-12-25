package com.example.bouquet.ordering.application;

import com.example.bouquet.ordering.domain.Cancellation;
import com.example.bouquet.ordering.domain.Customer;
import com.example.bouquet.ordering.domain.DeliveryPeriod;
import com.example.bouquet.ordering.domain.FoundOrder;
import com.example.bouquet.ordering.domain.ListedOrder;
import com.example.bouquet.ordering.domain.OfferedBouquet;
import com.example.bouquet.ordering.domain.Order;
import com.example.bouquet.ordering.domain.OrderInputRules;
import com.example.bouquet.ordering.domain.OrderNumber;
import com.example.bouquet.ordering.domain.OrderRepository;
import com.example.bouquet.ordering.domain.OrderRequest;
import com.example.bouquet.ordering.domain.OrderSearch;
import com.example.bouquet.ordering.domain.Recipient;
import com.example.bouquet.ordering.domain.RequiredMaterial;
import com.example.bouquet.ordering.domain.ShippingDate;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.FieldError;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 注文を確かめ、確定する（CT4）。花材が足りるかは確かめない（BR4.7）。 */
@Service
public class Ordering {

  /** 確かめの正本（OrderInputRules）の写し。画面での確かめに使う（SD23、BR28.1）。 */
  private static final InputRuleSet INPUT_RULES =
      new InputRuleSet(
          OrderInputRules.rules().stream()
              .map(rule ->
                  new FieldRule(
                      rule.field(),
                      rule.required(),
                      rule.maxLength(),
                      rule.maxCodePoints(),
                      rule.format().name().toLowerCase(Locale.ROOT),
                      rule.multiline()))
              .toList(),
          new PhoneRule(OrderInputRules.PHONE_DIGITS, OrderInputRules.PHONE_MAX_LENGTH));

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

  /** 欄ごとの入力の決まり（CT4）。時刻にもデータにも左右されないので、保存先も商品の窓口も読まない。 */
  public InputRuleSet getInputRules() {
    return INPUT_RULES;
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
      return placed(accepted.get(), !request.hasSameContentsAs(accepted.get()), true);
    }
    DeliveryPeriod period = periodAt(now);
    List<FieldError> invalid = request.inputErrors();
    if (!invalid.isEmpty()) {
      return new PlacementResult.InvalidInput(invalid);
    }
    if (request.isOutOf(period)) {
      return new PlacementResult.DeliveryDateOutOfRange(rangeOf(period));
    }
    Optional<Quote> current = lockedQuote(request.bouquetId());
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
    return placed(order, false, false);
  }

  /**
   * 条件に当てはまる受注の 1 ページを返す（CT5、PD23）。件数でページを丸めてから、その 1 ページを読む。ページがなければ全件を返す。
   * 選べる日は範囲だけで決め、届け日は出荷日の次の日にする（BR29.4）。
   */
  @Transactional(readOnly = true)
  public OrderPage listOrders(OrderQuery query, OffsetDateTime now) {
    OrderSearch asked = searchOf(query, now);
    int totalCount = orders.count(asked);
    OrderSearch search = asked.onPageWithin(totalCount);
    List<LocalDate> shippingDates = orders.shippingDates(search);
    List<ListedOrder> found = orders.findPage(search);
    return new OrderPage(
        found.stream().map(OrderSummary::of).toList(),
        totalCount,
        search.page(),
        search.appliedDeliveryDate(),
        search.appliedShippingDate(),
        shippingDates.stream().map(date -> date.plusDays(1)).toList(),
        shippingDates);
  }

  /**
   * 受注 1 件の内容を返す（CT5、PD25）。形の合わない番号は、保存先を読まずに見つからないとする（SD30）。
   * 受注と必要な花材を読み、花材の名前だけを今の名前で補う。名前の見つからない花材があれば、例外にする（RD41）。
   */
  @Transactional(readOnly = true)
  public Optional<OrderDetail> getOrder(String orderNumber, OffsetDateTime now) {
    return OrderNumber.parse(orderNumber)
        .flatMap(orders::find)
        .map(found -> detailOf(found, now.toLocalDate()));
  }

  private OrderDetail detailOf(FoundOrder found, LocalDate today) {
    Order order = found.order();
    Map<String, String> names = materialNames();
    List<OrderDetail.Material> materials =
        order.bouquet().materials().stream()
            .map(material ->
                new OrderDetail.Material(
                    material.materialId(),
                    nameOf(names, material.materialId()),
                    material.quantity()))
            .sorted(
                Comparator.comparing(OrderDetail.Material::materialName)
                    .thenComparing(OrderDetail.Material::materialId))
            .toList();
    return new OrderDetail(
        OrderSummary.of(found),
        new OrderDetail.Person(
            order.recipient().name(), order.recipient().address(), order.recipient().phone()),
        order.message(),
        new OrderDetail.Orderer(
            order.customer().name(), order.customer().phone(), order.customer().email()),
        order.bouquet().price(),
        materials,
        found.cancelledAt(),
        OrderCancellation.of(Cancellation.of(found.status(), order.shippingDate(), today)));
  }

  /** 受注を取り消す（CT5、W51）。答えは受注番号だけを持つ。 */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public CancelOutcome cancelOrder(String orderNumber, OffsetDateTime now) {
    Optional<OrderNumber> number = OrderNumber.parse(orderNumber);
    if (number.isEmpty()) {
      return new CancelOutcome.NotFound(orderNumber);
    }
    LocalDate today = now.toLocalDate();
    if (orders.cancel(number.get(), today, now.truncatedTo(ChronoUnit.SECONDS)) == 1) {
      return new CancelOutcome.Cancelled(orderNumber);
    }
    return orders
        .findState(number.get())
        .map(state ->
            refusal(orderNumber, Cancellation.of(state.status(), state.shippingDate(), today)))
        .orElseGet(() -> new CancelOutcome.NotFound(orderNumber));
  }

  /** 取り消せなかった理由。読み直して取り消せる状態なら、起きないはずのことなので故障にする（RD65）。 */
  private static CancelOutcome refusal(String orderNumber, Cancellation cancellation) {
    return switch (cancellation) {
      case ALREADY_CANCELLED -> new CancelOutcome.AlreadyCancelled(orderNumber);
      case TOO_LATE -> new CancelOutcome.TooLate(orderNumber);
      case POSSIBLE -> throw new IllegalStateException("取り消せる受注を取り消せませんでした");
    };
  }

  private static String nameOf(Map<String, String> names, String materialId) {
    String name = names.get(materialId);
    if (name == null) {
      throw new IllegalStateException("花材の名前が見つかりません: " + materialId);
    }
    return name;
  }

  private static OrderSearch searchOf(OrderQuery query, OffsetDateTime now) {
    return switch (query.scope()) {
      case UPCOMING ->
          OrderSearch.upcoming(now, query.deliveryDate(), query.shippingDate(), query.page());
      case PAST -> OrderSearch.past(now, query.deliveryDate(), query.shippingDate(), query.page());
    };
  }

  /** 両端の日を含めて、花材と出荷日ごとの出庫予定を返す。出庫のない組は入れない（CT6、BR5.2）。 */
  public List<Demand> getDemand(LocalDate from, LocalDate to) {
    return orders.sumDemand(from, to).stream().map(Demand::of).toList();
  }

  /** 花束の受注の件数。取り消した受注を含む（CT4、BR21.2）。 */
  public int countOrdersUsingBouquet(String bouquetId) {
    return orders.countUsingBouquet(bouquetId);
  }

  /** 必要な花材に入っている受注の件数。取り消した受注を含む（CT4、BR21.1）。 */
  public int countOrdersUsingMaterial(String materialId) {
    return orders.countUsingMaterial(materialId);
  }

  /** 「出す」の花束の、今の名前、価格、構成。注文できなければ空。行は押さえない。 */
  private Optional<Quote> currentQuote(String bouquetId) {
    return catalog.getBouquet(bouquetId).filter(BouquetView::listed).map(this::quoteOf);
  }

  /**
   * 確定のときの、「出す」の花束の今の名前、価格、構成。注文できなければ空。
   *
   * <p>番号の行のあと、花束、構成の花材の順に押さえてから読む。花束の保存や花材の削除と重なっても、どちらかが先に終わってから決まる（RD23）。
   */
  private Optional<Quote> lockedQuote(String bouquetId) {
    Optional<BouquetView> bouquet = catalog.lockBouquet(bouquetId).filter(BouquetView::listed);
    bouquet.ifPresent(found ->
        catalog.lockMaterials(found.recipe().stream().map(BouquetView.Line::materialId).toList()));
    return bouquet.map(this::quoteOf);
  }

  /** 花材の番号ごとの今の名前。ProductCatalog を 1 回だけ読む。 */
  private Map<String, String> materialNames() {
    return catalog.listMaterials().stream()
        .collect(Collectors.toMap(MaterialView::materialId, MaterialView::name));
  }

  private Quote quoteOf(BouquetView bouquet) {
    Map<String, String> names = materialNames();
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

  private static PlacementResult placed(Order order, boolean differsFromAccepted, boolean resent) {
    return new PlacementResult.Placed(
        order.number().text(),
        order.bouquet().name(),
        order.deliveryDate(),
        differsFromAccepted,
        resent);
  }
}
