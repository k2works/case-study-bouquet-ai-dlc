package com.example.bouquet.datechange.application;

import com.example.bouquet.datechange.domain.model.DomainViolation;
import com.example.bouquet.datechange.domain.model.request.DateChangeRequest;
import com.example.bouquet.datechange.domain.model.request.DateChangeRequestId;
import com.example.bouquet.datechange.domain.model.request.DateChangeRequestRepository;
import com.example.bouquet.datechange.domain.model.request.DateChangeRequestRepository.OpenRequestExists;
import com.example.bouquet.datechange.domain.model.request.RequestStatus;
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

    /** 判断の画面の在庫推移で、新しい出荷日の前後に示す日数。 */
    static final int TREND_DAYS = 7;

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

    /** 在庫推移の 1 日。{@code shortage} は、新しい出荷日に必要な数量に足りない印。 */
    public record DayView(LocalDate date, int projectedQuantity, int arrivalQuantity, int reservedQuantity,
                          int expiringQuantity, boolean shortage) {
    }

    /** 単品ごとの必要数量と、新しい出荷日を含む前後の在庫推移（この受注の確保を除いた値）。 */
    public record ItemTrend(long itemId, String itemName, int required, List<DayView> days) {
    }

    /**
     * 判断の画面の情報。{@code canConfirm} は、申込中で、確保を新しい出荷日へ移せるとき。足りないときは、足りない
     * 最初の単品と日を示す（確定の時点で改めて判定する）。
     */
    public record DecisionView(RequestView request, LocalDate newShipDate, List<ItemTrend> items, boolean canConfirm,
                               String shortageItemName, LocalDate firstShortageDate, String customerContact) {
        /** 連絡先は個人情報なので、文字列表現に出さない。 */
        @Override
        public String toString() {
            return "DecisionView[requestId=" + request.requestId() + "]";
        }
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

        /** 判断されないまま期限（元の出荷日の当日）を過ぎていた。申込は不可で閉じた。受注と確保は変わらない。 */
        record Expired() implements DecisionResult {
        }

        /** すでに確定か不可になっている（同時の二重の判断で、負けた側）。 */
        record AlreadyDecided(String statusLabel) implements DecisionResult {
        }
    }

    private static final String OPEN_EXISTS = "この受注には、すでに届け日の変更が申込中です。結果をお待ちください";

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
                throw new DateChangeViolation("orderId", OPEN_EXISTS);
            }
            DateChangeRequest saved = requests.save(
                    DateChangeRequest.request(orderId, newDeliveryDate, LocalDateTime.now(clock)));
            return saved.id().value();
        } catch (OrderViolation | DomainViolation e) {
            throw translate(e);
        } catch (OpenRequestExists e) {
            throw new DateChangeViolation("orderId", OPEN_EXISTS);
        }
    }

    /**
     * 申込を確定する（受注スタッフ）。在庫が足りれば、確保を新しい出荷日へ移し、受注の届け日を変える。
     * 足りなければ、何も変えずに申込を不可にして {@link DecisionResult.ShortOfStock} を返す。
     * 受注が確定できない状態になっていた（上限）、受注の更新が競り負けた、の場合は
     * {@link DateChangeViolation} で、全部を戻す。
     *
     * 出荷済・期限切れ（元の出荷日の当日以降、希望の出荷日が過去）の申込は、不可で閉じて
     * {@link DecisionResult.Expired} を返す。
     *
     * @param actor 判断した人（ログ用のログイン ID）
     */
    public DecisionResult confirm(long requestId, String actor) {
        DateChangeRequest request = lock(requestId);
        if (request.isDecided()) {
            return new DecisionResult.AlreadyDecided(request.status().label());
        }
        if (isExpired(request)) {
            close(request, "期限切れ（確定の操作）", actor);
            return new DecisionResult.Expired();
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
        } catch (OrderViolation | StockViolation | DomainViolation e) {
            throw translate(e);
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
     * 受注の状態・回数・期限は、受注に確かめさせる（規則を複製しない）。
     */
    @Transactional(readOnly = true)
    public Optional<String> obstacle(long customerId, long orderId) {
        Optional<String> byOrder = orders.deliveryDateChangeObstacle(customerId, orderId);
        if (byOrder.isPresent()) {
            return byOrder;
        }
        Optional<DateChangeRequest> open = requests.findOpenByOrderId(orderId);
        if (open.isPresent()) {
            return Optional.of(isExpired(open.get())
                    ? "この受注の届け日の変更の申込は、期限を過ぎています。お急ぎのときは、お店へお電話ください"
                    : OPEN_EXISTS);
        }
        return Optional.empty();
    }

    /** 申込を読む。 */
    @Transactional(readOnly = true)
    public Optional<RequestView> findRequest(long requestId) {
        return requests.findById(new DateChangeRequestId(requestId)).flatMap(this::toView);
    }

    /**
     * 判断の画面の情報。新しい出荷日の前後 {@value #TREND_DAYS} 日の在庫推移を、この受注の確保を除いて示す。
     * 在庫は読むだけ（ロックしない）。
     */
    @Transactional(readOnly = true)
    public Optional<DecisionView> decisionView(long requestId) {
        Optional<DateChangeRequest> found = requests.findById(new DateChangeRequestId(requestId));
        if (found.isEmpty()) {
            return Optional.empty();
        }
        DateChangeRequest request = found.get();
        Optional<RequestView> view = toView(request);
        Optional<OrderView> order = orders.findById(request.orderId());
        if (view.isEmpty() || order.isEmpty()) {
            return Optional.empty();
        }
        LocalDate newShipDate = request.requestedDeliveryDate().minusDays(1);
        LocalDate today = LocalDate.now(clock);
        LocalDate from = newShipDate.minusDays(TREND_DAYS).isBefore(today) ? today : newShipDate.minusDays(TREND_DAYS);
        LocalDate to = newShipDate.plusDays(TREND_DAYS);
        List<ItemTrend> items = order.get().lines().stream().map(line -> {
            StockService.ItemProjection projection = stock.projectionWithout(request.orderId(), line.itemId(), from, to);
            List<DayView> days = projection.projection().days().stream()
                    .map(d -> new DayView(d.date(), d.projectedQuantity(), d.arrivalQuantity(),
                            d.reservedQuantity(), d.expiringQuantity(),
                            d.date().equals(newShipDate) && d.projectedQuantity() < line.quantity()))
                    .toList();
            return new ItemTrend(line.itemId(), line.itemName(), line.quantity(), days);
        }).toList();
        boolean canMove = true;
        String shortageItem = null;
        LocalDate shortageDate = null;
        if (!request.isDecided()) {
            Outcome preview = stock.previewMove(request.orderId(), newShipDate,
                    order.get().lines().stream().map(LineView::itemId).toList());
            if (preview instanceof Outcome.Rejected rejected) {
                canMove = false;
                shortageItem = itemName(order.get(), rejected.itemId());
                shortageDate = rejected.firstShortageDate();
            }
        }
        String contact = orders.customerContact(order.get().customerId()).orElse("");
        return Optional.of(new DecisionView(view.get(), newShipDate, items, !request.isDecided() && canMove,
                shortageItem, shortageDate, contact));
    }

    /** 申込中の申込。いまの届け日が近い順。 */
    @Transactional(readOnly = true)
    public List<RequestView> openRequests() {
        return requests.findOpen().stream().map(this::toView).flatMap(Optional::stream)
                .sorted(java.util.Comparator.comparing(RequestView::currentDeliveryDate)).toList();
    }

    /** 受注の最新の申込の状態。受注の画面に結果を示すための読み取り（得意先の絞り込みは、呼ぶ側の画面が済ませている）。 */
    public record StatusView(String statusLabel, boolean open, LocalDate requestedDeliveryDate,
                             boolean confirmed, boolean rejected, boolean expired) {
    }

    /** 受注の最新の申込の状態。申込がなければ空。 */
    @Transactional(readOnly = true)
    public Optional<StatusView> statusOf(long orderId) {
        // 期限切れは、読むときに判定する（状態は書き換えない）。スタッフが閉じるまでの、実態とのずれを防ぐ
        return requests.findLatestByOrderId(orderId).map(r -> new StatusView(r.status().label(),
                r.status() == RequestStatus.REQUESTED, r.requestedDeliveryDate(),
                r.status() == RequestStatus.CONFIRMED, r.status() == RequestStatus.REJECTED,
                !r.isDecided() && isExpired(r)));
    }

    /** 届け日の変更が申込中の受注の ID。 */
    @Transactional(readOnly = true)
    public java.util.Set<Long> openOrderIds() {
        return requests.findOpen().stream().map(DateChangeRequest::orderId)
                .collect(java.util.stream.Collectors.toSet());
    }

    /** 得意先自身の受注の最新の申込。他の得意先の受注は、存在しないものとして空を返す。 */
    @Transactional(readOnly = true)
    public Optional<RequestView> latestFor(long customerId, long orderId) {
        return orders.findForCustomer(customerId, orderId)
                .flatMap(o -> requests.findLatestByOrderId(orderId)).flatMap(this::toView);
    }

    /**
     * 判断されないまま期限を過ぎた申込を、不可で閉じる。閉じた申込を返す（スタッフに知らせるため）。受注・確保・
     * 変更回数は変えない。スタッフが一覧・判断の画面を開いたときに呼ぶ（定時ジョブは作らない）。
     * 期限切れは、受注が出荷済、元の出荷日の当日以降、または希望の出荷日がすでに過去のとき。
     */
    public List<RequestView> closeExpired() {
        List<RequestView> closed = new java.util.ArrayList<>();
        for (DateChangeRequest request : requests.findOpen()) {
            if (isExpired(request) && requests.decide(request.reject(LocalDateTime.now(clock)))) {
                LOG.info("届け日の変更を不可で閉じました（期限切れ）: 担当=自動, 受注={}, 申込={}", request.orderId(),
                        request.id().value());
                toView(request).ifPresent(closed::add);
            }
        }
        return closed;
    }

    private boolean isExpired(DateChangeRequest request) {
        return orders.isPastDeliveryDateChangeDeadline(request.orderId())
                || request.requestedDeliveryDate().minusDays(1).isBefore(LocalDate.now(clock));
    }

    /** 受注の申込中の申込の番号（受注の画面から、判断の画面へ直接移るため）。 */
    @Transactional(readOnly = true)
    public Optional<Long> openRequestIdOf(long orderId) {
        return requests.findOpenByOrderId(orderId).map(r -> r.id().value());
    }

    private void close(DateChangeRequest request, String reason, String actor) {
        requests.decide(request.reject(LocalDateTime.now(clock)));
        LOG.info("届け日の変更を不可で閉じました（{}）: 担当={}, 受注={}, 申込={}", reason, actor, request.orderId(),
                request.id().value());
    }

    /** 受注・在庫・ドメインの違反を、画面が項目名で示せる {@link DateChangeViolation} にそろえる。 */
    private static DateChangeViolation translate(RuntimeException e) {
        return switch (e) {
            case OrderViolation v -> new DateChangeViolation(v.field(), v.getMessage());
            case StockViolation v -> new DateChangeViolation(v.field(), v.getMessage());
            case DomainViolation v -> new DateChangeViolation(v.field(), v.getMessage());
            default -> throw e;
        };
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
