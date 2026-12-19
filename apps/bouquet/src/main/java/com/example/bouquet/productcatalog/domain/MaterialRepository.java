package com.example.bouquet.productcatalog.domain;

import java.util.List;

/** 花材の保存先。 */
public interface MaterialRepository {

  /** すべての花材を、登録した順に返す（BR1.3）。 */
  List<Material> findAll();

  /** 花材を、いちばん後ろに足す。 */
  void add(Material material);
}
