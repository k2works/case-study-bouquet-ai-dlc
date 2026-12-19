package com.example.bouquet.ordering.application;

import com.example.bouquet.shared.FieldError;
import java.time.LocalDate;
import java.util.List;

/** 注文を確定した答え（CT4）。{@link Placed} のほかは、受注を作っていない。 */
public sealed interface PlacementResult {

  /**
   * 受注が 1 件ある。送り直しのときは、先に受け付けた受注の内容を入れる。
   *
   * @param orderNumber 受注番号
   * @param bouquetName 受け付けた花束の名前
   * @param deliveryDate 受け付けた届け日
   * @param differsFromAccepted 送り直した内容が、受け付けた内容と違うか（BR4.2）
   */
  record Placed(
      String orderNumber, String bouquetName, LocalDate deliveryDate, boolean differsFromAccepted)
      implements PlacementResult {}

  /** 必須の欄が空。 */
  record InvalidInput(List<FieldError> errors) implements PlacementResult {}

  /** 花束が「出さない」か、ない。 */
  record NotOrderable() implements PlacementResult {}

  /** 届け日が範囲の外。今の範囲を返す。 */
  record DeliveryDateOutOfRange(DeliveryRange range) implements PlacementResult {}

  /**
   * 価格か構成が、確認の画面で示したものから変わっていた。
   *
   * @param before 画面が渡したもの
   * @param current 今の内容
   */
  record QuoteChanged(Quote before, Quote current) implements PlacementResult {}
}
