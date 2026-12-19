package com.example.bouquet.ordering.application;

import com.example.bouquet.shared.FieldError;
import java.time.LocalDate;
import java.util.List;

/** 注文の内容を確かめた答え（CT4）。どの答えでも、何も保存していない。 */
public sealed interface OrderCheckResult {

  /**
   * このまま確定に進める。
   *
   * @param quote 花束の今の内容
   * @param deliveryDate 届け日
   * @param shippingDate 出荷日
   */
  record Ok(Quote quote, LocalDate deliveryDate, LocalDate shippingDate)
      implements OrderCheckResult {}

  /** 入力に誤りがある。 */
  record InvalidInput(List<FieldError> errors) implements OrderCheckResult {}

  /** 花束が「出さない」か、ない。 */
  record NotOrderable() implements OrderCheckResult {}
}
