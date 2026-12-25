package com.example.bouquet.ordering.application;

import com.example.bouquet.ordering.domain.OrderSearch;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * 受注の一覧の 1 ページ（CT5 の listOrders の ok）。受注は一覧の受注の形なので、文字にしても届け先の名前は出ない（BR9.1）。
 *
 * @param orders 示す受注。ページを受け取ったときは 50 件まで
 * @param totalCount 絞り込んだあとの全件数
 * @param page 実際に示すページ。ページを受け取ったときだけ
 * @param appliedDeliveryDate 実際に使った届け日の絞り込み
 * @param appliedShippingDate 実際に使った出荷日の絞り込み
 * @param selectableDeliveryDates その範囲に受注がある届け日。範囲の並びの順
 * @param selectableShippingDates その範囲に受注がある出荷日。範囲の並びの順
 */
public record OrderPage(
    List<OrderSummary> orders,
    int totalCount,
    OptionalInt page,
    Optional<LocalDate> appliedDeliveryDate,
    Optional<LocalDate> appliedShippingDate,
    List<LocalDate> selectableDeliveryDates,
    List<LocalDate> selectableShippingDates) {

  /** 1 ページの件数。画面の文はこの値から作る（Q8）。 */
  public static final int PAGE_SIZE = OrderSearch.PAGE_SIZE;
}
