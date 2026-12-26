package com.example.bouquet.shipping.application;

import com.example.bouquet.order.application.OrderService;
import com.example.bouquet.order.application.OrderService.LineView;
import com.example.bouquet.order.application.OrderService.OrderView;
import com.example.bouquet.order.application.OrderService.OrderViolation;
import com.example.bouquet.order.application.OrderService.ShipResult;
import com.example.bouquet.shipping.domain.model.shipment.Shipment;
import com.example.bouquet.shipping.domain.model.shipment.ShipmentId;
import com.example.bouquet.shipping.domain.model.shipment.ShipmentRepository;
import com.example.bouquet.stock.application.StockService;
import com.example.bouquet.stock.application.StockService.ConsumeOutcome;
import com.example.bouquet.stock.application.StockService.StockViolation;
import org.jmolecules.architecture.hexagonal.PrimaryPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;
import java.util.Set;
import java.util.Map;
import java.util.stream.Stream;

/**
 * 出荷の契約
 *
 * <p>出荷の登録は、在庫の消し込み（期限の近いロットから）、受注の出荷済、出荷の実績を、同じトランザクションで行う。
 * 全部成功するか、全部戻る。同じ受注の出荷は 1 回だけで、二重に登録されても在庫は 1 回しか減らない（冪等）。
 * 出荷日が過ぎて受注済のまま残った受注も、救済として登録できる（論点 10）。出荷日が今日より後の受注は登録できない。
 */
@Service
@Transactional
@PrimaryPort
public class ShippingService {

    /** 業務ルール違反（受注がない、出荷日が今日より後、など）。 */
    public static class ShippingViolation extends RuntimeException {
        private final String field;

        public ShippingViolation(String field, String message) {
            super(message);
            this.field = field;
        }

        public String field() {
            return field;
        }
    }

    /** 単品ごとの必要数量。当日の出荷対象の構成から求め、今日使える在庫と比べる。 */
    public record NeedView(long itemId, String itemName, int required, int available) {
        public boolean insufficient() {
            return required > available;
        }

        /** 足りない本数。足りていれば 0。 */
        public int shortfall() {
            return Math.max(required - available, 0);
        }
    }

    /**
     * 出荷一覧。{@code due} は出荷日が今日の受注済、{@code overdue} は出荷日が過ぎて受注済のまま残った受注（出荷漏れ）、
     * {@code needs} は {@code due} と {@code overdue} を今日出す場合の単品ごとの必要数量。
     * {@code shippedCount} は出荷日が今日で、すでに出荷済の受注の件数。{@code affectedOrderIds} は、不足の単品を
     * 構成に含む受注（出荷すると足りなくなるおそれのある受注）の番号。
     */
    public record ShippingBoard(LocalDate date, List<OrderView> due, List<OrderView> overdue, List<NeedView> needs,
                                int shippedCount, Set<Long> affectedOrderIds) {
        public ShippingBoard {
            affectedOrderIds = Set.copyOf(affectedOrderIds);
        }

        /** 受注の構成のうち、不足している単品の名前（原因の表示用）。不足がなければ空。 */
        public List<String> shortItemNames(OrderView order) {
            Set<Long> shortItems = needs.stream().filter(NeedView::insufficient).map(NeedView::itemId)
                    .collect(Collectors.toSet());
            return order.lines().stream().filter(l -> shortItems.contains(l.itemId())).map(LineView::itemName)
                    .distinct().toList();
        }
    }

    /** 出荷の登録の結果。足りないこと・すでに出荷済は通常の結果で、例外にしない。 */
    public sealed interface RegisterResult {
        record Registered(long shipmentId, long orderId) implements RegisterResult {
        }

        record AlreadyShipped() implements RegisterResult {
        }

        /** 実在庫が足りず登録されなかった。足りない単品と、使える数量・必要な数量を示す。 */
        record Insufficient(String itemName, int available, int required) implements RegisterResult {
        }
    }

    private final OrderService orders;
    private final StockService stock;
    private final ShipmentRepository shipments;
    private final Clock clock;

    public ShippingService(OrderService orders, StockService stock, ShipmentRepository shipments, Clock clock) {
        this.orders = orders;
        this.stock = stock;
        this.shipments = shipments;
        this.clock = clock;
    }

    /** 今日の出荷一覧。 */
    @Transactional(readOnly = true)
    public ShippingBoard board() {
        LocalDate today = LocalDate.now(clock);
        List<OrderView> due = new ArrayList<>();
        List<OrderView> overdue = new ArrayList<>();
        for (OrderView order : orders.shippableUpTo(today)) {
            (order.shipDate().equals(today) ? due : overdue).add(order);
        }
        List<NeedView> needs = needs(due, overdue);
        int shipped = orders.countShippedOn(today);
        return new ShippingBoard(today, due, overdue, needs, shipped, affected(due, overdue, needs));
    }

    /** 不足の単品を構成に含む受注の番号。 */
    private static Set<Long> affected(List<OrderView> due, List<OrderView> overdue, List<NeedView> needs) {
        Set<Long> shortItems = needs.stream().filter(NeedView::insufficient).map(NeedView::itemId)
                .collect(Collectors.toSet());
        return Stream.concat(due.stream(), overdue.stream())
                .filter(o -> o.lines().stream().anyMatch(l -> shortItems.contains(l.itemId())))
                .map(OrderView::orderId).collect(Collectors.toSet());
    }

    /** 今日出す受注（当日分と出荷漏れ）の単品ごとの必要数量。出荷漏れも、今日出すなら花材が要る。 */
    private List<NeedView> needs(List<OrderView> due, List<OrderView> overdue) {
        Map<Long, Integer> required = new LinkedHashMap<>();
        Map<Long, String> names = new LinkedHashMap<>();
        for (OrderView order : Stream.concat(due.stream(), overdue.stream()).toList()) {
            for (LineView line : order.lines()) {
                required.merge(line.itemId(), line.quantity(), Integer::sum);
                names.putIfAbsent(line.itemId(), line.itemName());
            }
        }
        if (required.isEmpty()) {
            return List.of();
        }
        Map<Long, Integer> available = stock.usableQuantities(List.copyOf(required.keySet()));
        return required.entrySet().stream()
                .map(e -> new NeedView(e.getKey(), names.get(e.getKey()), e.getValue(),
                        available.getOrDefault(e.getKey(), 0)))
                .toList();
    }

    /**
     * 出荷を登録する。実在庫が足りなければ、何も変えずに Insufficient を返す。
     * 受注がない、出荷日が今日より後、の場合は {@link ShippingViolation}。
     */
    public RegisterResult register(long orderId) {
        try {
            return doRegister(orderId);
        } catch (OrderViolation e) {
            throw new ShippingViolation(e.field(), e.getMessage());
        } catch (StockViolation e) {
            throw new ShippingViolation(e.field(), e.getMessage());
        }
    }

    private RegisterResult doRegister(long orderId) {
        if (!(orders.checkShippable(orderId) instanceof ShipResult.Shipped shippable)) {
            return new RegisterResult.AlreadyShipped();
        }
        ConsumeOutcome outcome = stock.consume(orderId, shippable.itemIds());
        if (outcome instanceof ConsumeOutcome.NotReserved) {
            // 同時に別の出荷が先に消し込んだ。出荷済なら冪等な結果で返し、そうでなければ確保の欠落として扱う
            if (orders.checkShippable(orderId) instanceof ShipResult.AlreadyShipped) {
                return new RegisterResult.AlreadyShipped();
            }
            throw new ShippingViolation("orderId", "この受注の確保がありません");
        }
        if (outcome instanceof ConsumeOutcome.Insufficient insufficient) {
            return new RegisterResult.Insufficient(itemName(orderId, insufficient.itemId()), insufficient.available(),
                    insufficient.required());
        }
        if (!(orders.markShipped(orderId) instanceof ShipResult.Shipped)) {
            // 消し込みの後に、受注がすでに出荷済になっていた。全部を戻す
            throw new IllegalStateException("受注の出荷済への更新が競合しました: " + orderId);
        }
        Shipment saved = shipments.save(Shipment.register(orderId, shippable.shipDate(),
                LocalDateTime.now(clock)));
        ShipmentId id = saved.id();
        return new RegisterResult.Registered(id.value(), orderId);
    }

    private String itemName(long orderId, long itemId) {
        return orders.findById(orderId).stream().flatMap(o -> o.lines().stream())
                .filter(l -> l.itemId() == itemId).map(LineView::itemName).findFirst().orElse("");
    }
}
