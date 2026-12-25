package com.example.bouquet.productcatalog.application;

import java.util.Optional;

/**
 * 商品一覧に出す花束（CT2）。構成は渡さない。
 *
 * @param bouquetId 花束の番号
 * @param name 花束名
 * @param price 税込みの価格（円）
 * @param photoDescription 写真の説明。写真がなければ空（U3。BR20.7）
 */
public record ListedBouquetView(
    String bouquetId, String name, int price, Optional<String> photoDescription) {

  /** 写真のない花束。 */
  public ListedBouquetView(String bouquetId, String name, int price) {
    this(bouquetId, name, price, Optional.empty());
  }
}
