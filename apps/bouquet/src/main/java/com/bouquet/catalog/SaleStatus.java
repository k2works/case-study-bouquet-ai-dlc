package com.bouquet.catalog;

import org.springframework.modulith.NamedInterface;

/** 花束の販売状態です。 */
@NamedInterface({"screen", "parts"})
public enum SaleStatus {
  /** 販売中。 */
  ON_SALE,
  /** 販売停止。U1 では、この状態にする操作はありません。 */
  STOPPED
}
