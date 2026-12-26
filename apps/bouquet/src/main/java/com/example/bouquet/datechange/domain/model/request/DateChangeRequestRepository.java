package com.example.bouquet.datechange.domain.model.request;

import org.jmolecules.architecture.hexagonal.SecondaryPort;
import org.jmolecules.ddd.annotation.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 届け日変更の申込リポジトリ
 *
 * <p>ドメインが定義するポート。実装は永続化のアダプターが持つ。
 */
@Repository
@SecondaryPort
public interface DateChangeRequestRepository {

    /** 新しい申込を保存し、採番された ID を持つ申込を返す。同じ受注に申込中があれば {@link OpenRequestExists}。 */
    DateChangeRequest save(DateChangeRequest request);

    Optional<DateChangeRequest> findById(DateChangeRequestId id);

    /** 行ロックをかけて読む（確定・不可の判断の先頭で使う。二重の判断を防ぐ）。 */
    Optional<DateChangeRequest> findByIdForUpdate(DateChangeRequestId id);

    /** 受注の申込中の申込。 */
    Optional<DateChangeRequest> findOpenByOrderId(long orderId);

    /** 受注の最新の申込（申込日時が新しいもの。結果の表示に使う）。 */
    Optional<DateChangeRequest> findLatestByOrderId(long orderId);

    /** 申込中の申込。申込日時の古い順。 */
    List<DateChangeRequest> findOpen();

    /**
     * 判断（確定・不可）を保存する。申込中のときだけ更新し、更新したかを返す（すでに判断済みなら false）。
     */
    boolean decide(DateChangeRequest decided);

    /** 同じ受注に申込中の申込がすでにあることを示す（同時の二重の申込）。 */
    class OpenRequestExists extends RuntimeException {
        public OpenRequestExists(long orderId) {
            super("この受注には、申込中の届け日の変更があります");
        }
    }
}
