package com.example.bouquet.productcatalog.domain;

import java.util.List;

/** 花束の保存先。 */
public interface BouquetRepository {

  /** すべての花束を、登録した順に返す（BR1.3）。 */
  List<Bouquet> findAll();

  /** 花束と構成を、いちばん後ろに足す。 */
  void add(Bouquet bouquet);
}
