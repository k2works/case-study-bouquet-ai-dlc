package com.bouquet.ordering.screen;

import com.bouquet.shared.DeliveryWindow;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;

/** 受注の画面用の入口です（契約 C4）。電話注文、受注の一覧、詳細、取り消しは受注スタッフ、ほかは得意先だけが使えます（BR23.3、BR38.1）。 */
public interface OrderingScreen {

  /**
   * 選べる届け日の範囲を読みます（BR17.4）。花束がない、または販売停止のときは、NOT_FOUND で断ります。
   *
   * <p>範囲が空のときも、範囲として返します（BR17.5）。
   */
  Result<DeliveryWindow> deliveryWindow(SessionToken token, long bouquetId);

  /** 注文の入力を、届け日の範囲も含めて確かめます。何も保存しません（BR1.1、BR17.2）。 */
  Result<OrderDraft> checkInput(SessionToken token, OrderEntry entry);

  /** 確定用の番号を発行します。確認の画面を開くたびに呼びます。24 時間を過ぎた記録は、ここで消します（BR4.3、BR18.1）。 */
  Result<SubmissionKey> issueSubmissionKey(SessionToken token);

  /**
   * WEB の注文を確定します（BR18.2、BR18.3）。
   *
   * <p>同じ確定用の番号の受注がすでにあれば、新しく作らず、最初の注文番号を返します。
   *
   * @param submissionKey 画面から送られた確定用の番号
   */
  Result<PlacedOrder> placeWebOrder(SessionToken token, String submissionKey, OrderEntry entry);

  /** 受注スタッフに、電話注文の確定用の番号を発行します。電話注文の画面を開くたびに呼びます（BR38.1、BR38.5）。 */
  Result<SubmissionKey> issuePhoneSubmissionKey(SessionToken token);

  /**
   * 電話で受けた注文を、受注スタッフが代わりに登録します（BR38）。確かめる順番は、WEB の注文の確定と同じです。
   *
   * <p>同じ確定用の番号の電話の受注がすでにあれば、新しく作らず、最初の注文番号を返します。
   */
  Result<PlacedOrder> placePhoneOrder(
      SessionToken token, String submissionKey, PhoneOrderEntry entry);

  /** 自分の注文を読みます。ほかの得意先の注文は、ないものとして断ります（BR23.2）。 */
  Result<OwnOrder> ownOrder(SessionToken token, OrderNumber orderNumber);

  /** 受注の一覧の 1 ページを読みます。出荷日、注文番号の順です（BR19.1〜BR19.3）。 */
  Result<OrderListPage> orders(SessionToken token, OrderListFilter filter);

  /** 受注の詳細を読みます。ない番号は NOT_FOUND で断ります（BR20.1）。 */
  Result<OrderDetail> orderDetail(SessionToken token, OrderNumber orderNumber);

  /**
   * 受注を取り消し、取り消した後の詳細を返します（BR21）。
   *
   * <p>すでに取消なら ALREADY_UPDATED、今日が出荷日以降なら CANCEL_TOO_LATE で断ります。
   */
  Result<OrderDetail> cancelOrder(SessionToken token, OrderNumber orderNumber);
}
