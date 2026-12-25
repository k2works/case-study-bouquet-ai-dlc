package com.example.bouquet.procurement.application;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.application.CatalogService.ItemInfo;
import com.example.bouquet.procurement.domain.model.DomainViolation;
import com.example.bouquet.procurement.domain.model.purchaseorder.OrderTerms;
import com.example.bouquet.procurement.domain.model.purchaseorder.PurchaseOrder;
import com.example.bouquet.procurement.domain.model.purchaseorder.PurchaseOrderId;
import com.example.bouquet.procurement.domain.model.purchaseorder.PurchaseOrderRepository;
import com.example.bouquet.stock.application.StockService;
import com.example.bouquet.stock.application.StockService.StockViolation;
import org.jmolecules.architecture.hexagonal.PrimaryPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * 発注の契約
 *
 * <p>発注の登録は在庫の入荷予定の登録と、入荷の登録は在庫の増加と、同じトランザクションで行う。どちらかが失敗すれば両方戻る。
 * 発注は人の操作でのみ登録する。システムが自動で発注することはない（BR-08）。
 */
@Service
@Transactional
@PrimaryPort
public class ProcurementService {

    private final PurchaseOrderRepository orders;
    private final CatalogService catalog;
    private final StockService stock;
    private final Clock clock;

    public ProcurementService(PurchaseOrderRepository orders, CatalogService catalog, StockService stock,
                              Clock clock) {
        this.orders = orders;
        this.catalog = catalog;
        this.stock = stock;
        this.clock = clock;
    }

    /** 発注を登録し、在庫の入荷予定に反映する。 */
    public PurchaseOrder place(long itemId, long supplierId, int quantity, LocalDate expectedDate) {
        ItemInfo item = catalog.findItemInfo(itemId)
                .orElseThrow(() -> new DomainViolation("itemId", "登録されていない単品です"));
        OrderTerms terms = new OrderTerms(item.purchaseUnit(), item.leadTimeDays(), item.supplierId());
        PurchaseOrder order = PurchaseOrder.place(itemId, supplierId, quantity, LocalDate.now(clock), expectedDate,
                terms);
        PurchaseOrder saved = orders.save(order);
        try {
            stock.registerExpectedArrival(saved.id().value(), itemId, expectedDate, quantity);
        } catch (StockViolation e) {
            // 在庫が拒んだら、発注も登録しない（同じトランザクションで取り消される）。画面が示せる違反に直す
            throw new DomainViolation(e.field(), e.getMessage());
        }
        return saved;
    }

    /** 入荷を登録し、在庫を増やす（入荷予定を実績のロットに置き換える）。 */
    public PurchaseOrder receive(long purchaseOrderId, LocalDate arrivalDate, int receivedQuantity, String note) {
        PurchaseOrder order = orders.findByIdForUpdate(new PurchaseOrderId(purchaseOrderId))
                .orElseThrow(() -> new DomainViolation("purchaseOrderId", "対応する発注がありません"));
        order.receive(arrivalDate, receivedQuantity, note, LocalDate.now(clock));
        orders.update(order);
        try {
            stock.receive(purchaseOrderId, order.itemId(), arrivalDate, receivedQuantity);
        } catch (StockViolation e) {
            throw new DomainViolation(e.field(), e.getMessage());
        }
        return orders.findById(order.id()).orElseThrow();
    }

    @Transactional(readOnly = true)
    public List<PurchaseOrder> list() {
        return orders.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<PurchaseOrder> find(long purchaseOrderId) {
        return orders.findById(new PurchaseOrderId(purchaseOrderId));
    }
}
