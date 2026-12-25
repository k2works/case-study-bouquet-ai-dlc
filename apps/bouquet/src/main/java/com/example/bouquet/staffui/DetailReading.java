package com.example.bouquet.staffui;

import com.example.bouquet.ordering.application.OrderDetail;
import java.util.Optional;

/**
 * S2 が、アドレスの受注番号の受注を読めたかどうかと、読めたときの内容（RD66、RD68）。知らせの選び方に渡す。
 *
 * <p>内容は個人情報を含むので、文字にしたときは種類だけを出す（BR9.1）。
 *
 * @param kind 読めたかどうかの種類
 * @param detail 読めたときの内容。ほかの種類では空
 */
record DetailReading(Kind kind, Optional<OrderDetail> detail) {

  /** 読めたかどうかの種類。 */
  enum Kind {
    /** 一覧と内容を読めた。 */
    READ,
    /** 一覧は読めて、その受注番号の受注がなかった。受注番号を選んでいないときも、これにする。 */
    NOT_FOUND,
    /** 一覧を読めなかった。 */
    LIST_FAILED,
    /** 一覧は読めて、内容を読めなかった。 */
    DETAIL_FAILED
  }

  static final DetailReading NOT_FOUND = new DetailReading(Kind.NOT_FOUND, Optional.empty());
  static final DetailReading LIST_FAILED = new DetailReading(Kind.LIST_FAILED, Optional.empty());
  static final DetailReading DETAIL_FAILED =
      new DetailReading(Kind.DETAIL_FAILED, Optional.empty());

  /** 読めた内容。 */
  static DetailReading read(OrderDetail detail) {
    return new DetailReading(Kind.READ, Optional.of(detail));
  }

  @Override
  public String toString() {
    return "DetailReading[" + kind + "]";
  }
}
