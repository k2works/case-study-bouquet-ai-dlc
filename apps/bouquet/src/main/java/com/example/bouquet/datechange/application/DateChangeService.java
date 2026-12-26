package com.example.bouquet.datechange.application;

import com.example.bouquet.datechange.domain.model.DomainViolation;
import com.example.bouquet.datechange.domain.model.request.DateChangeRequest;
import com.example.bouquet.datechange.domain.model.request.DateChangeRequestId;
import com.example.bouquet.datechange.domain.model.request.DateChangeRequestRepository;
import com.example.bouquet.datechange.domain.model.request.DateChangeRequestRepository.OpenRequestExists;
import com.example.bouquet.order.application.OrderService;
import com.example.bouquet.order.application.OrderService.LineView;
import com.example.bouquet.order.application.OrderService.OrderView;
import com.example.bouquet.order.application.OrderService.OrderViolation;
import com.example.bouquet.stock.application.StockService;
import com.example.bouquet.stock.application.StockService.Outcome;
import com.example.bouquet.stock.application.StockService.StockViolation;
import org.jmolecules.architecture.hexagonal.PrimaryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 届け日の変更の契約（US-17・US-18。ADR-0010）
 *
 * <p>得意先が申し込み、受注スタッフが確定か不可を判断する。確定は、申込の行ロック → 在庫の確保の移動 →
 * 受注の条件つき更新 → 申込の確定を、同じトランザクションで行う。どれかが失敗したら全部が戻る。
 * 在庫が足りないときは、何も移さず、申込を不可にする（通常の結果で、例外にしない）。
 * 変更回数が増えるのは確定のときだけで、不可は数えない。
 */
@Service
@Transactional
@PrimaryPort
public class DateChangeService {

    private static final Logger LOG = LoggerFactory.getLogger(DateChangeService.class);

    /** 業務ルール違反（受注がない、期限を過ぎた、申込中がある、など）。画面は、項目名で誤りを示す。 */
    public static class DateChangeViolation extends RuntimeException {
        private final String field;

        public DateChangeViolation(String field, String message) {
            super(message);
            this.field = field;
        }

        public String field() {
            return field;
        }
    }

    /** 申込の表示用の値。ドメインの型は渡さない。 */
    public record RequestView(long requestId, long orderId, long customerId, String customerName,
                              String productName, LocalDate currentDeliveryDate, LocalDate requestedDeliveryDate,
                              int changeCount, String statusLabel, boolean open, LocalDateTime requestedAt,
                              LocalDateTime decidedAt, List<LineView> lines) {
    }

    /** 判断の結果。在庫が足りない、すでに判断済みは、通常の結果で返す。 */
    public sealed interface DecisionResult {
        /** 確定した。受注の届け日が変わった。 */
        record Confirmed() implements DecisionResult {
        }

        /** 不可にした。 */
        record Rejected() implements DecisionResult {
        }

        /** 新しい出荷日に在庫が足りず、確定できなかった。申込は不可になり、受注と確保は変わらない。 */
        record ShortOfStock(String itemName, LocalDate firstShortageDate) implements DecisionResult {
        }

        /** すでに確定か不可になっている（同時の二重の判断で、負けた側）。 */
        record AlreadyDecided(String statusLabel) implements DecisionResult {
        }
    }

    private final DateChangeRequestRepository requests;
    private final OrderService orders;
    private final StockService stock;
    private final Clock clock;

    public DateChangeService(DateChangeRequestRepository requests, OrderService orders, StockService stock,
                             Clock clock) {
        this.requests = requests;
        this.orders = orders;
        this.stock = stock;
        this.clock = clock;
    }

    /**
     * 届け日の変更を申し込む（得意先）。受注と確保は変えない。申込の番号を返す。
     * 自分の受注でない、期限を過ぎた、変更回数の上限、申込中がある、などは {@link DateChangeViolation}。
     */
    public long request(long customerId, long orderId, LocalDate newDeliveryDate) {
        try {
            orders.checkDeliveryDateChange(customerId, orderId, newDeliveryDate);
            if (requests.findOpenByOrderId(orderId).isPresent()) {
                throw new DateChangeViolation("orderId", "この受注には、すでに届け日の変更が申込中です。結果をお待ちください");
            }
            DateChangeRequest saved = requests.save(
                    DateChangeRequest.request(orderId, newDeliveryDate, LocalDateTime.now(clock)));
            return saved.id().value();
        } catch (OrderViolation e) {
            throw new DateChangeViolation(e.field(), e.getMessage());
        } catch (DomainViolation e) {
            throw new DateChangeViolation(e.field(), e.getMessage());
        } catch (OpenRequestExists e) {
            throw new DateChangeViolation("orderId", "この受注には、すでに届け日の変更が申込中です。結果をお待ちください");
        }
    }

    /**
     * 申込を確定する（受注スタッフ）。在庫が足りれば、確保を新しい出荷日へ移し、受注の届け日を変える。
     * 足りなければ、何も変えずに申込を不可にして {@link DecisionResult.ShortOfStock} を返す。
     * 受注が確定できない状態になっていた（出荷済・上限）、受注の更新が競り負けた、の場合は
     * {@link DateChangeViolation} で、全部を戻す。
     *
     * @param actor 判断した人（ログ用のログイン ID）
     */
    public DecisionResult confirm(long requestId, String actor) {
        DateChangeRequest request = lock(requestId);
        if (request.isDecided()) {
            return new DecisionResult.AlreadyDecided(request.status().label());
        }
        LocalDate newDelivery = request.requestedDeliveryDate();
        try {
            OrderView order = orders.checkDeliveryDateChange(request.orderId(), newDelivery);
            List<Long> itemIds = order.lines().stream().map(LineView::itemId).toList();
            Outcome moved = stock.move(request.orderId(), newDelivery.minusDays(1), itemIds);
            if (moved instanceof Outcome.Rejected rejected) {
                requests.decide(request.reject(LocalDateTime.now(clock)));
                LOG.info("届け日の変更を不可にしました（在庫不足）: 担当={}, 受注={}, 申込={}", actor, request.orderId(),
                        requestId);
                return new DecisionResult.ShortOfStock(itemName(order, rejected.itemId()),
                        rejected.firstShortageDate());
            }
            orders.changeDeliveryDate(request.orderId(), newDelivery);
            if (!requests.decide(request.confirm(LocalDateTime.now(clock)))) {
                throw new DateChangeViolation("requestId", "この申込は、ほかの操作で判断されました");
            }
        } catch (OrderViolation e) {
            throw new DateChangeViolation(e.field(), e.getMessage());
        } catch (StockViolation e) {
            throw new DateChangeViolation(e.field(), e.getMessage());
        } catch (DomainViolation e) {
            throw new DateChangeViolation(e.field(), e.getMessage());
        }
        LOG.info("届け日の変更を確定しました: 担当={}, 受注={}, 申込={}", actor, request.orderId(), requestId);
        return new DecisionResult.Confirmed();
    }

    /** 申込を不可にする（受注スタッフ）。受注と確保は変えず、変更回数も増やさない。 */
    public DecisionResult reject(long requestId, String actor) {
        DateChangeRequest request = lock(requestId);
        if (request.isDecided()) {
            return new DecisionResult.AlreadyDecided(request.status().label());
        }
        if (!requests.decide(request.reject(LocalDateTime.now(clock)))) {
            return new DecisionResult.AlreadyDecided(
                    requests.findById(request.id()).map(r -> r.status().label()).orElse(""));
        }
        LOG.info("届け日の変更を不可にしました: 担当={}, 受注={}, 申込={}", actor, request.orderId(), requestId);
        return new DecisionResult.Rejected();
    }

    /**
     * 届け日の変更を申し込めない理由（申込の画面で示す）。申し込めるなら空。
     * 受注の規則は、いまの届け日の翌日を仮の新しい届け日にして、受注に確かめさせる（規則を複製しない）。
     */
    @Transactional(readOnly = true)
    public Optional<String> obstacle(long customerId, long orderId) {
        Optional<OrderView> order = orders.findForCustomer(customerId, orderId);
        if (order.isEmpty()) {
            return Optional.of("受注が見つかりません");
        }
        Optional<String> byOrder = orders.deliveryDateChangeObstacle(customerId, orderId,
                order.get().deliveryDate().plusDays(1));
        if (byOrder.isPresent()) {
            return byOrder;
        }
        if (requests.findOpenByOrderId(orderId).isPresent()) {
            return Optional.of("この受注には、すでに届け日の変更が申込中です。結果をお待ちください");
        }
        return Optional.empty();
    }

    /** 申込を読む。 */
    @Transactional(readOnly = true)
    public Optional<RequestView> findRequest(long requestId) {
        return requests.findById(new DateChangeRequestId(requestId)).flatMap(this::toView);
    }

    /** 申込中の申込。申込日時の古い順。 */
    @Transactional(readOnly = true)
    public List<RequestView> openRequests() {
        return requests.findOpen().stream().map(this::toView).flatMap(Optional::stream).toList();
    }

    /** 得意先自身の受注の最新の申込。他の得意先の受注は、存在しないものとして空を返す。 */
    @Transactional(readOnly = true)
    public Optional<RequestView> latestFor(long customerId, long orderId) {
        return orders.findForCustomer(customerId, orderId)
                .flatMap(o -> requests.findLatestByOrderId(orderId)).flatMap(this::toView);
    }

    private DateChangeRequest lock(long requestId) {
        return requests.findByIdForUpdate(new DateChangeRequestId(requestId))
                .orElseThrow(() -> new DateChangeViolation("requestId", "申込が見つかりません"));
    }

    private static String itemName(OrderView order, long itemId) {
        return order.lines().stream().filter(l -> l.itemId() == itemId).map(LineView::itemName).findFirst()
                .orElse("");
    }

    private Optional<RequestView> toView(DateChangeRequest request) {
        return orders.findById(request.orderId()).map(o -> new RequestView(request.id().value(), request.orderId(),
                o.customerId(), o.customerName(), o.productName(), o.deliveryDate(),
                request.requestedDeliveryDate(), o.changeCount(), request.status().label(),
                !request.isDecided(), request.requestedAt(), request.decidedAt(), o.lines()));
    }
}
