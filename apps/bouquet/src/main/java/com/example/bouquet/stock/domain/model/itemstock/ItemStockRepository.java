package com.example.bouquet.stock.domain.model.itemstock;

import org.jmolecules.architecture.hexagonal.SecondaryPort;
import org.jmolecules.ddd.annotation.Repository;

/**
 * 単品の在庫計画リポジトリ
 *
 * <p>ドメインが定義するポート。実装は永続化のアダプターが持つ。確保の判定や変更の前には、{@link #lock} で
 * 単品の行をロックする。複数の単品は、単品 ID の昇順にロックする（デッドロックの回避）。
 */
@Repository
@SecondaryPort
public interface ItemStockRepository {

    /** 行がなければ作り、行をロックして読む。変更の前に呼ぶ。 */
    ItemStock lock(ItemStockId id);

    /** ロックせずに読む。行がなければ、空の在庫計画を返す。表示用。 */
    ItemStock load(ItemStockId id);

    /** 変更を保存する。呼び出しの前に {@link #lock} で読んだものに限る。 */
    void save(ItemStock stock);
}
