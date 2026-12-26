package com.example.bouquet.shipping.domain.model.shipment;

import org.jmolecules.architecture.hexagonal.SecondaryPort;
import org.jmolecules.ddd.annotation.Repository;

import java.util.Optional;

/**
 * 出荷リポジトリ
 *
 * <p>ドメインが定義するポート。実装は永続化のアダプターが持つ。
 */
@Repository
@SecondaryPort
public interface ShipmentRepository {

    /** 新しい出荷を保存し、採番された ID を持つ出荷を返す。同じ受注の出荷がすでにあれば、保存せずに例外にする。 */
    Shipment save(Shipment shipment);

    Optional<Shipment> findByOrderId(long orderId);

    /** 同じ受注の出荷がすでにあることを示す（同時の二重の登録）。 */
    class DuplicateShipment extends RuntimeException {
        public DuplicateShipment(long orderId) {
            super("この受注の出荷はすでに登録されています");
        }
    }
}
