package com.example.bouquet.order.application;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.application.CatalogService.ProductInfo;
import com.example.bouquet.customer.application.CustomerService;
import com.example.bouquet.order.domain.model.DomainViolation;
import com.example.bouquet.order.domain.model.order.Destination;
import com.example.bouquet.order.domain.model.order.Order;
import com.example.bouquet.order.domain.model.order.OrderStatus;
import com.example.bouquet.order.domain.model.order.OrderId;
import com.example.bouquet.order.domain.model.order.OrderRepository;
import com.example.bouquet.order.domain.model.order.OrderSearch;
import com.example.bouquet.order.domain.model.order.OrderedLine;
import com.example.bouquet.order.domain.model.order.OrderingWindow;
import com.example.bouquet.stock.application.StockService;
import org.jmolecules.architecture.hexagonal.PrimaryPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 受注の契約
 *
 * <p>注文を、在庫の確保とともに 1 つのトランザクションで受け付ける。足りなければ受注も確保も残さない。
 * 同じ注文キーの再送は、新しい受注を作らず、最初の受注を返す（二重の確定の防止）。
 * 他の Unit の型（ドメイン）は使わず、各 Unit の契約だけを使う。
 */
@Service
@Transactional
@PrimaryPort
public class OrderService {

    /** 契約が呼び出し元に返す業務ルール違反。どの項目かを {@link #field()} で示す。 */
    public static class OrderViolation extends RuntimeException {

        private final String field;

        public OrderViolation(String field, String message) {
            super(message);
            this.field = field;
        }

        public String field() {
            return field;
        }
    }

    /** 注文の入力。注文キーは、注文の入力画面が発行し、二重の確定を防ぐ。 */
    public record PlaceCommand(long customerId, String orderKey, long productId, String destinationName,
                               String destinationAddress, String destinationPhone, LocalDate deliveryDate,
                               String message) {
    }

    /** 注文の結果。受け付けた、または在庫が足りず受け付けなかった。入力の誤りは {@link OrderViolation}。 */
    public sealed interface PlaceResult {
        /** 受け付けた。{@code duplicate} は、同じ注文キーがすでに受け付けられていたこと。 */
        record Placed(long orderId, boolean duplicate) implements PlaceResult {
        }

        /** 在庫が足りず受け付けなかった。足りない単品と、最初に足りなくなる日を示す。 */
        record Rejected(String itemName, LocalDate firstShortageDate) implements PlaceResult {
        }
    }

    /** 出荷済への更新の結果。すでに出荷済だったときは、冪等な結果（AlreadyShipped）で返す。 */
    public sealed interface ShipResult {
        /** 出荷済にした。在庫の消し込みに使う、構成の単品と、受注の出荷日。 */
        record Shipped(List<Long> itemIds, LocalDate shipDate) implements ShipResult {
        }

        record AlreadyShipped() implements ShipResult {
        }
    }

    /** 受注の構成の行。 */
    public record LineView(long itemId, String itemName, int quantity) {
    }

    /** 受注の表示用の値。ドメインの型は渡さない。 */
    public record OrderView(long orderId, long customerId, String customerName, long productId, String productName,
                            int price, LocalDate deliveryDate, LocalDate shipDate, String destinationName,
                            String destinationAddress, String destinationPhone, String message, String statusLabel,
                            int changeCount, LocalDateTime orderedAt, List<LineView> lines) {

        /**
         * 届け日の変更を申し込める候補か（受注済で、変更回数が上限未満）。画面が「届け日を変更する」を出す条件。
         * 期限（元の出荷日）と申込中は、申込の画面で理由つきで確かめる。
         */
        public boolean changeable() {
            return OrderStatus.ORDERED.label().equals(statusLabel) && changeCount < Order.MAX_CHANGES;
        }
    }

    private final OrderRepository orders;
    private final CatalogService catalog;
    private final StockService stock;
    private final CustomerService customers;
    private final OrderingWindow window;
    private final Clock clock;

    public OrderService(OrderRepository orders, CatalogService catalog, StockService stock,
                        CustomerService customers, OrderingWindow window, Clock clock) {
        this.orders = orders;
        this.catalog = catalog;
        this.stock = stock;
        this.customers = customers;
        this.window = window;
        this.clock = clock;
    }

    /** 注文を受け付ける。 */
    public PlaceResult place(PlaceCommand command) {
        Optional<Order> existing = command.orderKey() == null ? Optional.empty()
                : orders.findByOrderKey(command.orderKey());
        if (existing.isPresent()) {
            if (existing.get().customerId() != command.customerId()) {
                throw new OrderViolation("orderKey", "この注文キーは使えません");
            }
            return new PlaceResult.Placed(existing.get().id().value(), true);
        }
        ProductInfo product = catalog.findProductInfo(command.productId())
                .orElseThrow(() -> new OrderViolation("productId", "商品を選んでください"));
        Order order;
        try {
            order = Order.place(product.productId(), command.orderKey(), command.customerId(), product.name(),
                    product.price(), product.lines().stream().map(l -> new OrderedLine(l.itemId(), l.quantity()))
                            .toList(),
                    new Destination(command.destinationName(), command.destinationAddress(),
                            command.destinationPhone()),
                    command.deliveryDate(), command.message(), LocalDateTime.now(clock), window);
        } catch (DomainViolation e) {
            throw new OrderViolation(e.field(), e.getMessage());
        }
        OrderId id = orders.nextId();
        StockService.Outcome outcome;
        try {
            outcome = stock.reserve(id.value(), order.shipDate(), order.lines().stream()
                    .map(l -> new StockService.ReservationLine(l.itemId(), l.quantity())).toList());
        } catch (StockService.StockViolation e) {
            throw new OrderViolation("productId", e.getMessage());
        }
        if (outcome instanceof StockService.Outcome.Rejected rejected) {
            String itemName = catalog.findItemInfo(rejected.itemId()).map(CatalogService.ItemInfo::name)
                    .orElse("単品 " + rejected.itemId());
            return new PlaceResult.Rejected(itemName, rejected.firstShortageDate());
        }
        try {
            orders.save(order.withId(id));
        } catch (OrderRepository.DuplicateOrderKey e) {
            // 同時の二重の確定に負けた。例外でトランザクションを巻き戻し、確保も取り消す
            throw new OrderViolation("orderKey", "同じ注文がすでに受け付けられています");
        }
        // 届け先を得意先に保存する（次の注文でコピーして使う。US-15）。同じトランザクションなので、
        // 保存に失敗すれば注文も成立しない。拒否された注文はここに来ないので、届け先を残さない。
        try {
            // 受注に複写した届け先と同じ値を保存する（検証・strip 済み）
            customers.rememberDestination(order.customerId(), order.destination().name(),
                    order.destination().address(), order.destination().phone(), order.orderedAt());
        } catch (CustomerService.CustomerViolation e) {
            throw new OrderViolation(e.field(), e.getMessage());
        }
        return new PlaceResult.Placed(id.value(), false);
    }

    /**
     * 出荷日が指定の日以前で、受注済の受注を、出荷日の昇順で読む。出荷対象（指定の日が出荷日）と、
     * 出荷漏れ（出荷日が過ぎたもの）を含む。出荷の Unit が呼ぶ。
     */
    @Transactional(readOnly = true)
    public List<OrderView> shippableUpTo(LocalDate date) {
        return orders.findOrderedByShipDateUpTo(date).stream().map(this::toView).toList();
    }

    /**
     * 受注を出荷済にする。出荷の Unit が呼ぶ。
     *
     * <p>出荷日が今日以前の受注済だけを出荷済にできる（出荷日が過ぎたものは救済として出荷できる。論点 10）。
     * すでに出荷済なら、更新せず冪等な結果で返す。同時の二重の出荷も、更新が 1 回だけになる。
     * 受注がない、出荷日が今日より後、の場合は {@link OrderViolation}。
     */
    public ShipResult markShipped(long orderId) {
        ShipResult check = checkShippable(orderId);
        if (check instanceof ShipResult.Shipped && !orders.markShipped(new OrderId(orderId))) {
            return new ShipResult.AlreadyShipped();
        }
        return check;
    }

    /**
     * 受注を変えずに、出荷できるかを調べる。出荷できるなら Shipped（構成の単品と出荷日）、すでに出荷済なら
     * AlreadyShipped。受注がない、出荷日が今日より後、の場合は {@link OrderViolation}。
     */
    @Transactional(readOnly = true)
    public ShipResult checkShippable(long orderId) {
        Order order = orders.findById(new OrderId(orderId))
                .orElseThrow(() -> new OrderViolation("orderId", "受注が見つかりません"));
        try {
            order.ship(LocalDate.now(clock));
        } catch (DomainViolation e) {
            if ("status".equals(e.field())) {
                return new ShipResult.AlreadyShipped();
            }
            throw new OrderViolation(e.field(), e.getMessage());
        }
        return new ShipResult.Shipped(order.lines().stream().map(l -> l.itemId()).toList(), order.shipDate());
    }

    /** すべての受注を、届け日の昇順で読む（スタッフ）。 */
    @Transactional(readOnly = true)
    public List<OrderView> listAll() {
        return orders.findAll().stream().map(this::toView).toList();
    }

    /**
     * 条件（出荷日・届け日の期間、状態）をすべて満たす受注を、届け日の昇順で読む（スタッフ。US-08）。
     * 条件がなければ、すべての受注。
     */
    @Transactional(readOnly = true)
    public List<OrderView> search(OrderSearch search) {
        return orders.search(search).stream().map(this::toView).toList();
    }

    /** 出荷日が指定の日で、すでに出荷済の受注の件数（出荷一覧の「本日の出荷済」。出荷の Unit が使う契約）。 */
    @Transactional(readOnly = true)
    public int countShippedOn(LocalDate shipDate) {
        return orders.countShippedOn(shipDate);
    }

    /** 得意先自身の受注を、新しい順に読む。 */
    @Transactional(readOnly = true)
    public List<OrderView> listByCustomer(long customerId) {
        return orders.findByCustomerId(customerId).stream().map(this::toView).toList();
    }

    /** 受注を読む（スタッフ）。 */
    @Transactional(readOnly = true)
    public Optional<OrderView> findById(long orderId) {
        return orders.findById(new OrderId(orderId)).map(this::toView);
    }

    /** 得意先自身の受注を読む。他の得意先の受注は、存在しないものとして空を返す（存在を漏らさない。NFR-S-02）。 */
    @Transactional(readOnly = true)
    public Optional<OrderView> findForCustomer(long customerId, long orderId) {
        return orders.findById(new OrderId(orderId)).filter(o -> o.customerId() == customerId).map(this::toView);
    }

    /**
     * 届け日の変更を申し込めるかを検査する（得意先の申込）。受注は変えず、現在の受注を返す。
     * 他の得意先の受注は、存在しないものとして断る（存在を漏らさない）。条件を満たさなければ {@link OrderViolation}。
     */
    @Transactional(readOnly = true)
    public OrderView checkDeliveryDateChange(long customerId, long orderId, LocalDate newDeliveryDate) {
        Order order = orders.findById(new OrderId(orderId)).filter(o -> o.customerId() == customerId)
                .orElseThrow(() -> new OrderViolation("orderId", "受注が見つかりません"));
        return checked(order, newDeliveryDate);
    }

    /**
     * 得意先の受注の届け日を変更できない理由（状態・回数・期限）。変更できるなら空。例外を投げない（画面が
     * 理由を示すための読み取り）。日付の入力は検査しない。他の得意先の受注は、存在しないものとして理由を返す。
     */
    @Transactional(readOnly = true)
    public Optional<String> deliveryDateChangeObstacle(long customerId, long orderId) {
        Optional<Order> order = orders.findById(new OrderId(orderId)).filter(o -> o.customerId() == customerId);
        if (order.isEmpty()) {
            return Optional.of("受注が見つかりません");
        }
        return order.get().changeObstacle(LocalDate.now(clock)).map(DomainViolation::getMessage);
    }

    /**
     * 届け日の変更を申し込める期限を過ぎているか（受注が出荷済、または元の出荷日の当日以降）。受注がなければ
     * 偽。判断されないまま期限を過ぎた申込を閉じるために使う。変更回数の上限は、期限ではないので含めない。
     */
    @Transactional(readOnly = true)
    public boolean isPastDeliveryDateChangeDeadline(long orderId) {
        return orders.findById(new OrderId(orderId))
                .flatMap(o -> o.changeObstacle(LocalDate.now(clock)))
                .map(v -> v.field().equals("status") || v.field().equals("shipDate")).orElse(false);
    }

    /** 得意先の連絡先（スタッフが申込の相談をするため）。個人情報なので、判断の画面にだけ使う。 */
    @Transactional(readOnly = true)
    public Optional<String> customerContact(long customerId) {
        return customers.detail(customerId).map(d -> d.summary().contact());
    }

    /** 届け日の変更ができるかを検査する（スタッフの判断。得意先の絞り込みなし）。 */
    @Transactional(readOnly = true)
    public OrderView checkDeliveryDateChange(long orderId, LocalDate newDeliveryDate) {
        Order order = orders.findById(new OrderId(orderId))
                .orElseThrow(() -> new OrderViolation("orderId", "受注が見つかりません"));
        return checked(order, newDeliveryDate);
    }

    private OrderView checked(Order order, LocalDate newDeliveryDate) {
        try {
            order.changeDeliveryDate(newDeliveryDate, LocalDate.now(clock));
        } catch (DomainViolation e) {
            throw new OrderViolation(e.field(), e.getMessage());
        }
        return toView(order);
    }

    /**
     * 届け日の変更を適用する（変更の確定。確保の移動のあとに、同じトランザクションで呼ぶ）。
     *
     * <p>呼ばれた時点の受注を読み直し、条件つきで更新する。受注の行ロックは使わず、読んだあとに出荷・別の変更が
     * 入っていたら（更新件数 0）{@link OrderViolation} にして、呼び出し側のトランザクションを巻き戻させる
     * （ADR-0010）。受注がない、条件を満たさない、の場合も {@link OrderViolation}。
     */
    public void changeDeliveryDate(long orderId, LocalDate newDeliveryDate) {
        Order before = orders.findById(new OrderId(orderId))
                .orElseThrow(() -> new OrderViolation("orderId", "受注が見つかりません"));
        Order after;
        try {
            after = before.changeDeliveryDate(newDeliveryDate, LocalDate.now(clock));
        } catch (DomainViolation e) {
            throw new OrderViolation(e.field(), e.getMessage());
        }
        if (!orders.applyDeliveryDateChange(before, after)) {
            throw new OrderViolation("orderId", "この受注は、ほかの操作で更新されました。もう一度確かめてください");
        }
    }

    private OrderView toView(Order order) {
        String customerName = customers.findInfo(order.customerId()).map(CustomerService.CustomerInfo::name)
                .orElse("");
        List<LineView> lines = order.lines().stream()
                .map(l -> new LineView(l.itemId(),
                        catalog.findItemInfo(l.itemId()).map(CatalogService.ItemInfo::name).orElse(""),
                        l.quantity()))
                .toList();
        return new OrderView(order.id().value(), order.customerId(), customerName, order.productId(),
                order.productName(), order.price(), order.deliveryDate(), order.shipDate(),
                order.destination().name(), order.destination().address(), order.destination().phone(),
                order.message(), order.status().label(), order.changeCount(), order.orderedAt(), lines);
    }
}
