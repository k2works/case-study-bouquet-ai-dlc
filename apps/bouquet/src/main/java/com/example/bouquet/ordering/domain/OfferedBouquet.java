package com.example.bouquet.ordering.domain;

import java.util.List;
import java.util.Set;

/**
 * ある時点の花束の内容。受注は、注文時のものを写して持つ（BR4.5）。
 *
 * @param bouquetId 花束の番号
 * @param name 花束名
 * @param price 税込みの価格（円）
 * @param materials 花材と本数
 */
public record OfferedBouquet(
    String bouquetId, String name, int price, List<RequiredMaterial> materials) {

  /** 花材を、あとから変えられない並びにする。 */
  public OfferedBouquet {
    materials = List.copyOf(materials);
  }

  /** 価格と構成が同じか。名前と、構成の行の順番の違いは、変わったとみなさない（BR4.3）。 */
  public boolean hasSameTermsAs(OfferedBouquet other) {
    return price == other.price
        && materials.size() == other.materials.size()
        && Set.copyOf(materials).equals(Set.copyOf(other.materials));
  }
}
