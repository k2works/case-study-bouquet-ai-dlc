package com.bouquet.ordering.internal;

import com.bouquet.accounts.parts.Operator;
import com.bouquet.ordering.screen.OrderDraft;
import com.bouquet.ordering.screen.OrderEntry;
import com.bouquet.shared.Result;

/**
 * 受注の入口ごとに変わる部分です。WEB の注文（U4）と電話注文（U8）は、確かめる順番と書き込みを共有し、ここだけを変えます。
 *
 * <p>変わるのは、受付方法、入力の検査、注文した人の情報の取り方、会員の番号、同じ番号の受注を本人のものとみなす範囲です（BR38.5、BR38.6）。
 */
interface OrderIntake {

  /** 受注に書く受付方法です。 */
  OrderChannel channel();

  /** 入力を、最後まで調べます。注文した人の情報を入力から取る入口は、その検査も含みます（BR17.2、BR38.2）。 */
  Result<Checked> check(OrderEntry entry);

  /** 書き込みの直前に、注文した人の氏名と電話番号を決めます（BR4.5、BR38.6）。 */
  Result<Orderer> ordererOf(Operator operator, Checked checked);

  /** 受注に書く会員の番号です。会員でなければ null です。 */
  Long customerIdOf(Operator operator);

  /** 同じ確定用の番号の受注がすでにあるとき、その最初の注文番号を操作者に返してよいかを決めます（BR18.2、BR38.5）。 */
  boolean mayReplay(OrderWrites.SubmittedOrder existing, Operator operator);

  /**
   * 検査を終えた入力です。
   *
   * @param typed 入力から取った、注文した人の情報。会員の情報から取る入口では null
   */
  record Checked(OrderDraft draft, Orderer typed) {

    @Override
    public String toString() {
      return "Checked[***]";
    }
  }

  /** 注文した人の氏名と電話番号です。ログに出ないように、文字にしても中身を見せません（BR1.4）。 */
  record Orderer(String name, String phone) {

    @Override
    public String toString() {
      return "Orderer[***]";
    }
  }
}
