package com.example.bouquet.catalogremoval.application;

import java.util.List;

/** 消せるかの確かめと、削除の答え（CT3、RemovalCheck）。 */
public sealed interface RemovalOutcome {

  /** 消せる。確かめるだけの操作の答え。 */
  record Removable() implements RemovalOutcome {}

  /** 消した。 */
  record Removed() implements RemovalOutcome {}

  /** 先に消されていた。 */
  record NotFound() implements RemovalOutcome {}

  /**
   * 使われている花材。
   *
   * @param bouquetNames 構成に入れている花束の名前。登録した順
   * @param orderCount 受注の件数。取り消したものを含む
   * @param remainingStock 在庫の本数の合計
   * @param remainingArrivals 入荷予定の本数の合計
   */
  record MaterialInUse(
      List<String> bouquetNames, int orderCount, int remainingStock, int remainingArrivals)
      implements RemovalOutcome {

    /** 並びを写して持つ。 */
    public MaterialInUse {
      bouquetNames = List.copyOf(bouquetNames);
    }

    boolean inUse() {
      return !bouquetNames.isEmpty()
          || orderCount > 0
          || remainingStock > 0
          || remainingArrivals > 0;
    }
  }

  /**
   * 受注のある花束。
   *
   * @param orderCount 受注の件数。取り消したものを含む
   */
  record BouquetInUse(int orderCount) implements RemovalOutcome {}
}
