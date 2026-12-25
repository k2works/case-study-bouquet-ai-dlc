package com.example.bouquet.productcatalog.application;

import com.example.bouquet.productcatalog.domain.Bouquet;
import com.example.bouquet.productcatalog.domain.BouquetPhoto;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * ほかの部品に見せる花束（CT2）。
 *
 * @param bouquetId 花束の番号
 * @param name 花束名
 * @param price 税込みの価格（円）
 * @param recipe 構成
 * @param listed 商品一覧に出すか
 * @param photo 写真の、中身を除いた内容。なければ空（U3）
 * @param changedAt 最後に直した日時。一度も直していなければ空（U3）
 * @param version 版の番号
 */
public record BouquetView(
    String bouquetId,
    String name,
    int price,
    List<Line> recipe,
    boolean listed,
    Optional<Photo> photo,
    Optional<OffsetDateTime> changedAt,
    int version) {

  /**
   * 構成の行。
   *
   * @param materialId 花材の番号
   * @param quantity 本数
   */
  public record Line(String materialId, int quantity) {}

  /**
   * 写真の、中身を除いた内容。
   *
   * @param format jpeg か png か webp
   * @param width 幅
   * @param height 高さ
   * @param description 写真の説明
   */
  public record Photo(String format, int width, int height, String description) {}

  /** 構成を写して持つ。 */
  public BouquetView {
    recipe = List.copyOf(recipe);
  }

  /** 写真がなく、一度も直していない花束。 */
  public BouquetView(
      String bouquetId, String name, int price, List<Line> recipe, boolean listed, int version) {
    this(bouquetId, name, price, recipe, listed, Optional.empty(), Optional.empty(), version);
  }

  static BouquetView of(Bouquet bouquet) {
    return new BouquetView(
        bouquet.bouquetId(),
        bouquet.name(),
        bouquet.price(),
        bouquet.recipe().stream()
            .map(line -> new Line(line.materialId(), line.quantity()))
            .toList(),
        bouquet.listed(),
        bouquet.photo().map(BouquetView::photoOf),
        bouquet.changedAt(),
        bouquet.version());
  }

  private static Photo photoOf(BouquetPhoto photo) {
    return new Photo(photo.format().code(), photo.width(), photo.height(), photo.description());
  }
}
