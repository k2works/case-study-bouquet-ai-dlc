package com.bouquet.catalog;

import org.springframework.modulith.NamedInterface;

/** 花束の販売状態です。 */
@NamedInterface({"screen", "parts"})
public enum SaleStatus {
  /** 販売中。 */
  ON_SALE,
  /** 販売停止。得意先の画面には出ず、注文もできません（BR15.1、BR15.2）。 */
  STOPPED
}
