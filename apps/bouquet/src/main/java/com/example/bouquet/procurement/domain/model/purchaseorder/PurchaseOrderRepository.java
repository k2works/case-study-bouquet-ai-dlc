package com.example.bouquet.procurement.domain.model.purchaseorder;

import org.jmolecules.architecture.hexagonal.SecondaryPort;
import org.jmolecules.ddd.annotation.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 発注リポジトリ
 *
 * <p>ドメインが定義するポート。実装は永続化のアダプターが持つ。
 */
@Repository
@SecondaryPort
public interface PurchaseOrderRepository {

    /** 新しい発注を保存し、採番された ID を持つ発注を返す。 */
    PurchaseOrder save(PurchaseOrder order);

    /** 入荷の登録を保存する（状態の更新と入荷の追加）。 */
    void update(PurchaseOrder order);

    Optional<PurchaseOrder> findById(PurchaseOrderId id);

    /** 行をロックして読む。入荷の登録の前に使い、二重の入荷を防ぐ。 */
    Optional<PurchaseOrder> findByIdForUpdate(PurchaseOrderId id);

    /** 入荷予定日の昇順（同じ日は発注の順）。 */
    List<PurchaseOrder> findAll();
}
