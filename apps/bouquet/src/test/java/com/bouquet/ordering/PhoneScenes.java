package com.bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.ordering.screen.OrderEntry;
import com.bouquet.ordering.screen.PhoneOrderEntry;
import com.bouquet.shared.Result;

/** 電話注文のテストで使う、例用の入力です。本物の氏名、電話番号、住所は使いません。 */
final class PhoneScenes {

  static final String ORDERER_NAME = "例 電話子";
  static final String ORDERER_PHONE = "000-0000-0101";

  private PhoneScenes() {}

  /** 届け日だけを変えられる、正しい入力です。 */
  static PhoneOrderEntry entry(long bouquetId, String deliveryDate) {
    return new PhoneOrderEntry(ORDERER_NAME, ORDERER_PHONE, order(bouquetId, deliveryDate));
  }

  static OrderEntry order(long bouquetId, String deliveryDate) {
    return new OrderEntry(
        String.valueOf(bouquetId),
        deliveryDate,
        "例 花子",
        "東京都例区例町 1-2-3",
        "000-0000-0002",
        "ひみつのお祝い");
  }

  static <T> T value(Result<T> result) {
    assertThat(result).isInstanceOf(Result.Ok.class);
    return ((Result.Ok<T>) result).value();
  }
}
