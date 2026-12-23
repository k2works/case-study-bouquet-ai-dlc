package com.bouquet.ordering.parts;

import java.time.LocalDate;
import java.util.List;

/** 受注の部品用の入口です（契約 C5）。在庫の推移を求める部品だけが使います。画面からは呼べません。 */
public interface OrderingParts {

  /**
   * 取り消していない受注の、ある単品の数量を、出荷日ごとに合計します。
   *
   * <p>両端の日を含みます。from は今日より前でもかまいません。出庫のない日の行は返しません。数量だけを返し、注文番号と得意先の情報は返しません。
   *
   * @param to from より前なら、空の一覧を返します
   * @return 出荷日の早い順
   */
  List<OutboundDay> outbound(long itemId, LocalDate from, LocalDate to);
}
