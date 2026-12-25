package com.example.bouquet.inventory.domain;

import java.util.List;
import java.util.Optional;

/** 現在の在庫の保存先。 */
public interface StockRepository {

  /** 花材の在庫を探す。一度も入力していなければ空。 */
  Optional<Stock> find(String materialId);

  /** 入力してあるすべての在庫を読む。 */
  List<Stock> findAll();

  /** 花材の在庫を押さえてから読む。ひとまとまりが終わるまで、ほかの人は変えられない（RD9）。 */
  Optional<Stock> findForUpdate(String materialId);

  /**
   * 1 つ前の版と入れ替える。版の番号が 1 なら、初めての記録として足す（RD3）。
   *
   * @return 入れ替えたら true。先に変更があれば、何も変えずに false
   */
  boolean replace(Stock next);

  /** 花材の在庫を、入荷分と一緒に消す。花材を消すときだけ使う（BR21.5）。 */
  void remove(String materialId);
}
