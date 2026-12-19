package com.bouquet.ordering.screen;

import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import java.util.List;

/** 受注の画面用の入口です（契約 C4）。受注の一覧は受注スタッフ、ほかは得意先だけが使えます。 */
public interface OrderingScreen {

  /** 注文の入力を確かめます。何も保存しません（BR1.1）。 */
  Result<OrderDraft> checkInput(SessionToken token, OrderEntry entry);

  /** 確定用の番号を発行します。確認の画面を開くたびに呼びます（BR4.3）。 */
  Result<SubmissionKey> issueSubmissionKey(SessionToken token);

  /**
   * WEB の注文を確定します（BR4.4〜BR4.7）。
   *
   * @param submissionKey 画面から送られた確定用の番号
   */
  Result<PlacedOrder> placeWebOrder(SessionToken token, String submissionKey, OrderEntry entry);

  /** 自分の注文を読みます。ほかの得意先の注文は、ないものとして断ります（BR5.4）。 */
  Result<OwnOrder> ownOrder(SessionToken token, OrderNumber orderNumber);

  /** すべての受注を、注文番号の順に読みます（BR4.9）。 */
  Result<List<OrderListRow>> orders(SessionToken token);
}
