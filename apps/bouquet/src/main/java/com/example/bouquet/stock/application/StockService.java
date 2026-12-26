package com.example.bouquet.stock.application;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.application.CatalogService.ItemInfo;
import com.example.bouquet.stock.domain.model.DomainViolation;
import com.example.bouquet.stock.domain.model.disposal.DisposalReason;
import com.example.bouquet.stock.domain.model.itemstock.ItemStock;
import com.example.bouquet.stock.domain.model.itemstock.ItemStockId;
import com.example.bouquet.stock.domain.model.itemstock.ItemStockRepository;
import com.example.bouquet.stock.domain.model.itemstock.ConsumeResult;
import com.example.bouquet.stock.domain.model.itemstock.ReserveResult;
import com.example.bouquet.stock.domain.model.simulation.Projection;
import org.jmolecules.architecture.hexagonal.PrimaryPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Set;

/**
 * 在庫の契約
 *
 * <p>他の Unit（発注・受注・出荷・届け日変更）が呼ぶ入口。入荷予定の登録、入荷、確保・解放・移動、廃棄、在庫推移を提供する。
 * 呼び出し側のトランザクションに参加し、同一のトランザクションで動く。複数の単品は、単品 ID の昇順にロックし
 * （デッドロックの回避）、全部確保できたときだけ保存する（全部成功か全部失敗）。
 */
@Service
@Transactional
@PrimaryPort
public class StockService {

    /** 確保の 1 行（単品と数量）。 */
    public record ReservationLine(long itemId, int quantity) {
    }

    /** 確保・移動の結果。拒否は通常の結果で、足りない単品と、最初に足りなくなる日を示す。 */
    public sealed interface Outcome {
        record Accepted() implements Outcome {
        }

        record Rejected(long itemId, LocalDate firstShortageDate) implements Outcome {
        }
    }

    /** 出荷の消し込みの結果。実在庫が足りないことは通常の結果で、足りない単品と数を示す。 */
    public sealed interface ConsumeOutcome {
        record Consumed() implements ConsumeOutcome {
        }

        record Insufficient(long itemId, int available, int required) implements ConsumeOutcome {
        }

        /**
         * 受注の確保がない。すでに出荷で消し込まれた（同時の二重の出荷で負けた）場合など。
         * 例外にしないのは、呼び出し側のトランザクションを rollback-only にしないため。
         */
        record NotReserved() implements ConsumeOutcome {
        }
    }

    /** 単品ごとの在庫推移。 */
    public record ItemProjection(long itemId, String itemName, Projection projection) {
    }

    private final ItemStockRepository stocks;
    private final CatalogService catalog;
    private final Clock clock;

    /**
     * 在庫の契約が、呼び出し元（他の Unit）に返す業務ルール違反
     *
     * <p>在庫のドメインの違反（{@code stock.domain} の型）は、他の Unit に漏らさない。他の Unit は、この例外だけを受け取る。
     * どの項目が違反したかを {@link #field()} で示す。
     */
    public static class StockViolation extends RuntimeException {

        private final String field;

        public StockViolation(String field, String message) {
            super(message);
            this.field = field;
        }

        public String field() {
            return field;
        }
    }

    public StockService(ItemStockRepository stocks, CatalogService catalog, Clock clock) {
        this.stocks = stocks;
        this.catalog = catalog;
        this.clock = clock;
    }

    /**
     * 発注済の入荷予定を登録する。品質維持日数は、登録時の単品の値で決める。
     *
     * <p>発注の Unit が呼ぶ。違反は、契約の例外（{@link StockViolation}）で返す。
     */
    public void registerExpectedArrival(long purchaseOrderId, long itemId, LocalDate expectedDate, int quantity) {
        try {
            ItemInfo item = requireItem(itemId);
            ItemStock stock = stocks.lock(new ItemStockId(itemId));
            stock.registerExpectedArrival(purchaseOrderId, expectedDate, quantity, item.shelfLifeDays());
            stocks.save(stock);
        } catch (DomainViolation e) {
            throw new StockViolation(e.field(), e.getMessage());
        }
    }

    /**
     * 入荷を受け入れる。入荷予定を実績のロットに置き換える。確保が不足に転じても拒否しない。
     *
     * <p>発注の Unit が呼ぶ。違反は、契約の例外（{@link StockViolation}）で返す。
     */
    public void receive(long purchaseOrderId, long itemId, LocalDate arrivalDate, int quantity) {
        try {
            ItemInfo item = requireItem(itemId);
            ItemStock stock = stocks.lock(new ItemStockId(itemId));
            stock.receive(purchaseOrderId, arrivalDate, quantity, item.shelfLifeDays());
            stocks.save(stock);
        } catch (DomainViolation e) {
            throw new StockViolation(e.field(), e.getMessage());
        }
    }

    /**
     * 受注の確保。全部の単品が足りるときだけ確保し、足りなければ何も変えない。
     *
     * <p>受注の Unit が呼ぶ。違反は、契約の例外（{@link StockViolation}）で返す。
     */
    public Outcome reserve(long orderId, LocalDate shipDate, List<ReservationLine> lines) {
        try {
            return doReserve(orderId, shipDate, lines);
        } catch (DomainViolation e) {
            throw new StockViolation(e.field(), e.getMessage());
        }
    }

    private Outcome doReserve(long orderId, LocalDate shipDate, List<ReservationLine> lines) {
        List<ReservationLine> ordered = sortedUnique(lines);
        LocalDate today = LocalDate.now(clock);
        List<ItemStock> locked = lockAll(ordered.stream().map(ReservationLine::itemId).toList());
        for (int i = 0; i < ordered.size(); i++) {
            ReservationLine line = ordered.get(i);
            ReserveResult result = locked.get(i).reserve(orderId, shipDate, line.quantity(), today);
            if (result instanceof ReserveResult.Rejected rejected) {
                return new Outcome.Rejected(line.itemId(), rejected.firstShortageDate());
            }
        }
        locked.forEach(stocks::save);
        return new Outcome.Accepted();
    }

    /** 受注の確保を解放する。違反は、契約の例外（{@link StockViolation}）で返す。 */
    public void release(long orderId, List<Long> itemIds) {
        try {
            for (ItemStock stock : lockAll(sortedIds(itemIds))) {
                stock.release(orderId);
                stocks.save(stock);
            }
        } catch (DomainViolation e) {
            throw new StockViolation(e.field(), e.getMessage());
        }
    }

    /**
     * 受注の確保を新しい出荷日へ移す。全部移せるときだけ移し、移せなければ元のまま。
     * 違反は、契約の例外（{@link StockViolation}）で返す。
     */
    public Outcome move(long orderId, LocalDate newShipDate, List<Long> itemIds) {
        try {
            return doMove(orderId, newShipDate, itemIds);
        } catch (DomainViolation e) {
            throw new StockViolation(e.field(), e.getMessage());
        }
    }

    private Outcome doMove(long orderId, LocalDate newShipDate, List<Long> itemIds) {
        List<Long> ids = sortedIds(itemIds);
        LocalDate today = LocalDate.now(clock);
        List<ItemStock> locked = lockAll(ids);
        for (int i = 0; i < ids.size(); i++) {
            ReserveResult result = locked.get(i).move(orderId, newShipDate, today);
            if (result instanceof ReserveResult.Rejected rejected) {
                return new Outcome.Rejected(ids.get(i), rejected.firstShortageDate());
            }
        }
        locked.forEach(stocks::save);
        return new Outcome.Accepted();
    }

    /**
     * 出荷で消し込む。受注の確保の分だけ、今日使えるロットから品質維持期限の近い順に減らし、確保を消す。
     * 全部の単品で足りるときだけ消し込み、足りなければ何も変えない。
     *
     * <p>出荷の Unit が呼ぶ。違反は、契約の例外（{@link StockViolation}）で返す。
     */
    public ConsumeOutcome consume(long orderId, List<Long> itemIds) {
        try {
            return doConsume(orderId, itemIds);
        } catch (DomainViolation e) {
            throw new StockViolation(e.field(), e.getMessage());
        }
    }

    private ConsumeOutcome doConsume(long orderId, List<Long> itemIds) {
        List<Long> ids = sortedIds(itemIds);
        LocalDate today = LocalDate.now(clock);
        List<ItemStock> locked = lockAll(ids);
        for (int i = 0; i < ids.size(); i++) {
            ConsumeResult result;
            try {
                result = locked.get(i).consume(orderId, today);
            } catch (DomainViolation e) {
                if ("orderId".equals(e.field())) {
                    return new ConsumeOutcome.NotReserved();
                }
                throw e;
            }
            if (result instanceof ConsumeResult.Insufficient insufficient) {
                return new ConsumeOutcome.Insufficient(ids.get(i), insufficient.available(), insufficient.required());
            }
        }
        locked.forEach(stocks::save);
        return new ConsumeOutcome.Consumed();
    }

    /** 単品ごとの、今日使えるロットの合計。出荷の Unit が、出荷対象の不足の判定に使う。 */
    @Transactional(readOnly = true)
    public Map<Long, Integer> usableQuantities(List<Long> itemIds) {
        LocalDate today = LocalDate.now(clock);
        Map<Long, Integer> result = new LinkedHashMap<>();
        for (long itemId : sortedIds(itemIds)) {
            result.put(itemId, stocks.load(new ItemStockId(itemId)).usableQuantity(today));
        }
        return result;
    }

    /** ロットを選んで廃棄する。確保が不足に転じても拒否しない。 */
    public void dispose(long itemId, long lotId, int quantity, DisposalReason reason, String note) {
        requireItem(itemId);
        ItemStock stock = stocks.lock(new ItemStockId(itemId));
        stock.dispose(lotId, quantity, reason, note, LocalDate.now(clock));
        stocks.save(stock);
    }

    /** 単品の在庫推移を求める。保存しない。 */
    @Transactional(readOnly = true)
    public Projection projection(long itemId, LocalDate from, LocalDate to) {
        return loadAligned(requireItem(itemId)).project(from, to);
    }

    /** 単品の在庫推移を、単品名を添えて求める。表示用。 */
    @Transactional(readOnly = true)
    public ItemProjection projectionOf(long itemId, LocalDate from, LocalDate to) {
        ItemInfo item = requireItem(itemId);
        return new ItemProjection(itemId, item.name(), loadAligned(item).project(from, to));
    }

    /** 単品の在庫推移を、受注の確保を除いて、単品名を添えて求める。表示用（届け日の変更の判断）。 */
    @Transactional(readOnly = true)
    public ItemProjection projectionWithout(long orderId, long itemId, LocalDate from, LocalDate to) {
        ItemInfo item = requireItem(itemId);
        return new ItemProjection(itemId, item.name(), loadAligned(item).projectWithout(orderId, from, to));
    }

    /**
     * 受注の確保を新しい出荷日へ移せるかを試算する。ロックも保存もしない（判断の画面で、確定できるかを示すため）。
     * 確定の時点で足りるかは、{@link #move} が改めて判定する。
     */
    @Transactional(readOnly = true)
    public Outcome previewMove(long orderId, LocalDate newShipDate, List<Long> itemIds) {
        try {
            LocalDate today = LocalDate.now(clock);
            for (long itemId : sortedIds(itemIds)) {
                ReserveResult result = loadAligned(requireItem(itemId)).move(orderId, newShipDate, today);
                if (result instanceof ReserveResult.Rejected rejected) {
                    return new Outcome.Rejected(itemId, rejected.firstShortageDate());
                }
            }
            return new Outcome.Accepted();
        } catch (DomainViolation e) {
            throw new StockViolation(e.field(), e.getMessage());
        }
    }

    /** 単品の在庫計画（ロット・入荷予定・確保・廃棄）を読む。表示用。 */
    @Transactional(readOnly = true)
    public ItemStock stockOf(long itemId) {
        return loadAligned(requireItem(itemId));
    }

    /** すべての単品の在庫推移を、単品 ID の順に求める。 */
    @Transactional(readOnly = true)
    public List<ItemProjection> projectAll(LocalDate from, LocalDate to) {
        return catalog.listItemInfos().stream()
                .map(item -> new ItemProjection(item.itemId(), item.name(), loadAligned(item).project(from, to)))
                .toList();
    }

    /** 在庫を読み、入荷予定の期限を、単品の現在の品質維持日数で数える（US-02）。 */
    private ItemStock loadAligned(ItemInfo item) {
        ItemStock stock = stocks.load(new ItemStockId(item.itemId()));
        stock.alignExpectedArrivals(item.shelfLifeDays());
        return stock;
    }

    private ItemInfo requireItem(long itemId) {
        return catalog.findItemInfo(itemId)
                .orElseThrow(() -> new DomainViolation("itemId", "登録されていない単品です"));
    }

    /** 単品 ID の昇順にロックして読む。 */
    private List<ItemStock> lockAll(List<Long> ascendingIds) {
        List<ItemStock> locked = new ArrayList<>();
        for (long id : ascendingIds) {
            ItemInfo item = requireItem(id);   // 存在の検査が先。ロックを持ったまま catalog を読まない
            ItemStock stock = stocks.lock(new ItemStockId(id));
            stock.alignExpectedArrivals(item.shelfLifeDays());
            locked.add(stock);
        }
        return locked;
    }

    private static List<ReservationLine> sortedUnique(List<ReservationLine> lines) {
        Set<Long> seen = new HashSet<>();
        for (ReservationLine line : lines) {
            if (!seen.add(line.itemId())) {
                throw new DomainViolation("lines", "同じ単品を 2 回指定できません");
            }
        }
        return lines.stream().sorted(Comparator.comparingLong(ReservationLine::itemId)).toList();
    }

    private static List<Long> sortedIds(List<Long> itemIds) {
        return itemIds.stream().distinct().sorted().toList();
    }
}
