package com.example.bouquet.ordering.domain;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/** 受注の保存先。 */
public interface OrderRepository {

  /** 最後に配った番号の行を押さえて読む。押さえた確定が終わるまで、ほかの確定はここで待つ（RD2）。 */
  OrderNumber lockLastNumber();

  /** 同じ値で送られた受注を探す。 */
  Optional<Order> findBySubmissionKey(String submissionKey);

  /** 受注と必要な花材を足し、その番号を最後に配った番号にする。 */
  void add(Order order);

  /** 条件に合う受注を、条件の並びで読む（PD23 の 3）。同じ日は受注日時の早い順、次に受注番号の小さい順（BR5.1、BR29.2）。 */
  List<ListedOrder> findPage(OrderSearch search);

  /** 範囲と絞り込みに合う受注の件数（PD23 の 1）。 */
  int count(OrderSearch search);

  /** 範囲の中の重ならない出荷日を、範囲の向きに並べる。絞り込みは使わない（PD23 の 2、BR29.4）。 */
  List<LocalDate> shippingDates(OrderSearch search);

  /** 受注を 1 件、注文時の花束と必要な花材、状態を添えて読む（PD25）。なければ空。 */
  Optional<FoundOrder> find(OrderNumber number);

  /**
   * 受け付けた受注で、出荷日が今日より後のときだけ取り消す（BR43.2、RD65）。状態を cancelled に、取り消した日時を入れる。
   *
   * @param today 日本時間の今日
   * @param cancelledAt 取り消した日時。秒に切り捨てて渡す
   * @return 取り消した受注の数。取り消せなければ 0
   */
  int cancel(OrderNumber number, LocalDate today, OffsetDateTime cancelledAt);

  /** 受注の状態と出荷日だけを読む（LC27、PD38）。なければ空。 */
  Optional<OrderState> findState(OrderNumber number);

  /** 出荷日が両端の間にある受注の出庫予定を、花材と出荷日ごとに足し合わせる。取り消した受注は除く（BR5.2）。 */
  List<MaterialDemand> sumDemand(LocalDate from, LocalDate to);

  /** 花束の受注の件数。取り消した受注を含む（BR21.2）。 */
  int countUsingBouquet(String bouquetId);

  /** 必要な花材に入っている受注の件数。取り消した受注を含む（BR21.1）。 */
  int countUsingMaterial(String materialId);
}
