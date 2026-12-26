package com.example.bouquet.order.domain.model.order;

import org.jmolecules.architecture.hexagonal.SecondaryPort;
import org.jmolecules.ddd.annotation.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * 受注リポジトリ
 *
 * <p>ドメインが定義するポート。実装は永続化のアダプターが持つ。
 */
@Repository
@SecondaryPort
public interface OrderRepository {

    /**
     * 受注 ID を先に採番する。在庫の確保は受注 ID を要するため、保存より先に採番する。
     * 拒否された注文の番号は欠番になる。
     */
    OrderId nextId();

    /** 採番済みの ID を持つ新しい受注を保存する。同じ注文キーがあれば {@link DuplicateOrderKey}。 */
    void save(Order order);

    Optional<Order> findById(OrderId id);

    Optional<Order> findByOrderKey(String orderKey);

    /** 届け日の昇順（同じ日は受注の順）。 */
    List<Order> findAll();

    /** 出荷日が指定の日で、出荷済の受注の件数（SQL で数える。受注を読み込まない）。 */
    int countShippedOn(LocalDate shipDate);

    /** 条件（出荷日・届け日の期間、状態）をすべて満たす受注。届け日の昇順（同じ日は受注の順）。 */
    List<Order> search(OrderSearch search);

    /** 得意先の受注。注文日時の新しい順。 */
    List<Order> findByCustomerId(long customerId);

    /**
     * 受注を出荷済にする。受注済のときだけ更新し、更新したかを返す。すでに出荷済なら更新せず false
     * （同時の二重の出荷で、負けた側を見分ける）。
     */
    boolean markShipped(OrderId id);

    /**
     * 届け日の変更を適用する。読んだときの状態（受注済・変更回数・版）が変わっていないときだけ更新し、更新したかを返す
     * （更新件数 0 なら false。変更の確定と、出荷・別の変更が競ったとき、負けた側を見分ける。ADR-0010）。
     * 受注の行ロックは使わない。
     *
     * @param before 読んだときの受注（条件に使う）
     * @param after  {@link Order#changeDeliveryDate} で変更した受注（新しい値）
     */
    boolean applyDeliveryDateChange(Order before, Order after);

    /** 受注済で、出荷日が指定の日以前の受注。出荷日の昇順（同じ日は受注の順）。出荷対象と出荷漏れ。 */
    List<Order> findOrderedByShipDateUpTo(LocalDate date);

    /** 注文キーが重複したことを示す（同時の二重の確定）。 */
    class DuplicateOrderKey extends RuntimeException {
        public DuplicateOrderKey(String orderKey) {
            super("同じ注文キーの受注があります");
        }
    }
}
