package com.bouquet.ordering.parts;

import java.util.List;

/**
 * 個人情報を消した会員の、番号と、あわせて消した受注の注文番号です。
 *
 * @param orderNumbers 注文番号の小さい順
 */
public record ErasedCustomer(long customerId, List<Long> orderNumbers) {

  public ErasedCustomer {
    orderNumbers = List.copyOf(orderNumbers);
  }
}
