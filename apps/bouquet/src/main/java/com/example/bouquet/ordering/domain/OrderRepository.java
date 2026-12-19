package com.example.bouquet.ordering.domain;

import java.time.LocalDate;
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

  /** 出荷日が決めた日以降の受注を、出荷日の近い順に読む。同じ日は受注日時の早い順、次に受注番号の小さい順（BR5.1）。 */
  List<ListedOrder> findShippingFrom(LocalDate first);

  /** 出荷日が両端の間にある受注の出庫予定を、花材と出荷日ごとに足し合わせる。取り消した受注は除く（BR5.2）。 */
  List<MaterialDemand> sumDemand(LocalDate from, LocalDate to);
}
