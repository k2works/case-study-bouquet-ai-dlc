package com.example.bouquet.order.domain.model.order;

import com.example.bouquet.order.domain.model.DomainViolation;
import org.jmolecules.ddd.annotation.AggregateRoot;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 受注
 *
 * <p>得意先からの 1 件の注文。1 受注 = 1 商品 = 1 届け先（BR-01）。出荷日は届け日の前日で、届け日から導出する（BR-02）。
 * 商品名・価格・構成は受注時に複写して持つ。注文キーは、同じ注文の二重の確定を防ぐ（冪等性）。
 * 状態は受注済 → 出荷済のみ。
 */
@AggregateRoot
public class Order {

    /** 届け日の変更の上限（1 受注につき 3 回。要件の決定 A-35）。DB の CHECK と同じ値。 */
    public static final int MAX_CHANGES = 3;

    private final OrderId id;
    private final String orderKey;
    private final long customerId;
    private final long productId;
    private final String productName;
    private final int price;
    private final List<OrderedLine> lines;
    private final Destination destination;
    private final LocalDate deliveryDate;
    private final String message;
    private final OrderStatus status;
    private final int changeCount;
    private final LocalDateTime orderedAt;
    private final long version;

    private Order(OrderId id, String orderKey, long customerId, long productId, String productName, int price,
                  List<OrderedLine> lines, Destination destination, LocalDate deliveryDate, String message,
                  OrderStatus status, int changeCount, LocalDateTime orderedAt, long version) {
        this.id = id;
        this.orderKey = orderKey;
        this.customerId = customerId;
        this.productId = productId;
        this.productName = productName;
        this.price = price;
        this.lines = List.copyOf(lines);
        this.destination = destination;
        this.deliveryDate = deliveryDate;
        this.message = message;
        this.status = status;
        this.changeCount = changeCount;
        this.orderedAt = orderedAt;
        this.version = version;
    }

    /**
     * 注文を受け付ける。締めと届け日を検査し、受注済の受注を作る。条件を満たさなければ {@link DomainViolation}。
     * 在庫が足りるかは、ここでは検査しない（在庫の確保の契約が判断する）。
     */
    public static Order place(long productId, String orderKey, long customerId, String productName, int price,
                              List<OrderedLine> lines, Destination destination, LocalDate deliveryDate,
                              String message, LocalDateTime orderedAt, OrderingWindow window) {
        if (orderKey == null || orderKey.isBlank() || orderKey.length() > 40) {
            throw new DomainViolation("orderKey", "注文キーは 1〜40 文字で指定してください");
        }
        if (lines == null || lines.isEmpty()) {
            throw new DomainViolation("productId", "商品の構成が空のため、注文できません");
        }
        if (deliveryDate == null) {
            throw new DomainViolation("deliveryDate", "届け日を入力してください");
        }
        LocalDate earliestShip = window.earliestShipDate(orderedAt);
        LocalDate shipDate = deliveryDate.minusDays(1);
        if (shipDate.isBefore(earliestShip)) {
            throw new DomainViolation("deliveryDate", "届け日が早すぎます。" + earliestShip.plusDays(1)
                    + " 以降を指定してください");
        }
        String normalizedMessage = message == null || message.isBlank() ? null : message.strip();
        if (normalizedMessage != null && normalizedMessage.length() > 500) {
            throw new DomainViolation("message", "お届けメッセージは 500 文字以内で入力してください");
        }
        return new Order(null, orderKey, customerId, productId, productName, price, lines, destination, deliveryDate,
                normalizedMessage, OrderStatus.ORDERED, 0, orderedAt, 0);
    }

    /** 保存された受注を復元する。 */
    public static Order restore(OrderId id, String orderKey, long customerId, long productId, String productName,
                                int price, List<OrderedLine> lines, Destination destination, LocalDate deliveryDate,
                                String message, OrderStatus status, int changeCount, LocalDateTime orderedAt,
                                long version) {
        return new Order(id, orderKey, customerId, productId, productName, price, lines, destination, deliveryDate,
                message, status, changeCount, orderedAt, version);
    }

    /** 採番された ID を持つ受注を返す。 */
    public Order withId(OrderId newId) {
        return new Order(newId, orderKey, customerId, productId, productName, price, lines, destination,
                deliveryDate, message, status, changeCount, orderedAt, version);
    }

    /**
     * 出荷する。受注済の受注だけを、出荷済にする。
     *
     * <p>出荷日が今日以前なら出荷できる。出荷日が過ぎて受注済のまま残った受注も、救済として出荷できる（論点 10）。
     * 出荷日が今日より後なら出荷できない。
     */
    public Order ship(LocalDate today) {
        if (status != OrderStatus.ORDERED) {
            throw new DomainViolation("status", "この受注はすでに出荷済です");
        }
        if (shipDate().isAfter(today)) {
            throw new DomainViolation("shipDate", "出荷日（" + shipDate() + "）が今日より後の受注は出荷できません");
        }
        return new Order(id, orderKey, customerId, productId, productName, price, lines, destination, deliveryDate,
                message, OrderStatus.SHIPPED, changeCount, orderedAt, version);
    }

    /**
     * 届け日を変更する（変更の申込を確定したとき）。届け日・出荷日が新しくなり、変更回数が 1 増える。
     *
     * <p>受注済で、変更回数が 3 回未満で、元の出荷日が今日より後のときだけ変更できる（出荷日の当日以降は、
     * 期限を過ぎている）。新しい出荷日は今日以降で、元の届け日とは別の日にする（在庫が足りるかは、在庫の
     * 確保の契約が判断する）。条件を満たさなければ {@link DomainViolation}。
     */
    public Order changeDeliveryDate(LocalDate newDeliveryDate, LocalDate today) {
        Optional<DomainViolation> obstacle = changeObstacle(today);
        if (obstacle.isPresent()) {
            throw obstacle.get();
        }
        if (newDeliveryDate == null) {
            throw new DomainViolation("deliveryDate", "届け日を入力してください");
        }
        if (newDeliveryDate.minusDays(1).isBefore(today)) {
            throw new DomainViolation("deliveryDate", "届け日が早すぎます。" + today.plusDays(1)
                    + " 以降を指定してください");
        }
        if (newDeliveryDate.equals(deliveryDate)) {
            throw new DomainViolation("deliveryDate", "いまの届け日と同じです。別の日を指定してください");
        }
        return new Order(id, orderKey, customerId, productId, productName, price, lines, destination,
                newDeliveryDate, message, status, changeCount + 1, orderedAt, version);
    }

    /**
     * 届け日の変更を申し込めない状態の理由。申し込めるなら空。日付の入力には触れない（状態・回数・期限だけ）。
     * 申込の画面が、仮の日付を作らずに理由を示すために使う。
     */
    /** 届け日の変更を申し込める期限を過ぎているか（出荷済、または元の出荷日の当日以降）。変更回数は含めない。 */
    public boolean isPastChangeDeadline(LocalDate today) {
        return status != OrderStatus.ORDERED || !shipDate().isAfter(today);
    }

    public Optional<DomainViolation> changeObstacle(LocalDate today) {
        if (status != OrderStatus.ORDERED) {
            return Optional.of(new DomainViolation("status", "出荷済の受注は、届け日を変更できません"));
        }
        if (changeCount >= MAX_CHANGES) {
            return Optional.of(new DomainViolation("changeCount", "届け日の変更は " + MAX_CHANGES
                    + " 回までです。これ以上変更できません"));
        }
        if (!shipDate().isAfter(today)) {
            return Optional.of(new DomainViolation("shipDate", "出荷日（" + shipDate()
                    + "）の当日以降は、届け日の変更を申し込めません"));
        }
        return Optional.empty();
    }

    /** 出荷日。届け日の前日（BR-02）。 */
    public LocalDate shipDate() {
        return deliveryDate.minusDays(1);
    }

    public OrderId id() {
        return id;
    }

    public String orderKey() {
        return orderKey;
    }

    public long customerId() {
        return customerId;
    }

    public long productId() {
        return productId;
    }

    public String productName() {
        return productName;
    }

    public int price() {
        return price;
    }

    public List<OrderedLine> lines() {
        return lines;
    }

    public Destination destination() {
        return destination;
    }

    public LocalDate deliveryDate() {
        return deliveryDate;
    }

    public String message() {
        return message;
    }

    public OrderStatus status() {
        return status;
    }

    public int changeCount() {
        return changeCount;
    }

    public LocalDateTime orderedAt() {
        return orderedAt;
    }

    public long version() {
        return version;
    }

    @Override
    public String toString() {
        return "Order[" + (id == null ? "新規" : id.value()) + ", " + status + ", 届け日 " + deliveryDate + "]";
    }
}
