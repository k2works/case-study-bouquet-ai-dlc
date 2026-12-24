package com.bouquet.shared;

/** 業務の部品が断る理由の種類です（契約 C0）。 */
public enum RefusalReason {
  /** ログインしていない。 */
  NOT_LOGGED_IN,
  /** 最後の操作から 2 時間たち、ログインが切れた。 */
  SESSION_EXPIRED,
  /** 得意先のログインで、スタッフ向けの機能を使おうとした。 */
  STAFF_ONLY,
  /** スタッフのログインで、得意先向けの機能を使おうとした。 */
  CUSTOMER_ONLY,
  /** スタッフだが、使える役割を持っていない。 */
  ROLE_MISSING,
  /** 対象がない。ほかの人のものであるときも同じ。 */
  NOT_FOUND,
  /** 入力の誤りがある。 */
  INVALID_INPUT,
  /** 画面を開いた後に、ほかの人が先に保存した（BR16.1）。 */
  ALREADY_UPDATED,
  /** 確定しようとした花束が、販売停止になっている（BR15.2）。 */
  BOUQUET_STOPPED,
  /** 受注を取り消そうとしたが、今日が出荷日以降で、もう取り消せない（BR21.1）。 */
  CANCEL_TOO_LATE,
  /** ログインで、メールアドレスとパスワードの組が合わない。どちらの誤りかは区別しない（BR2.4）。 */
  CREDENTIALS_MISMATCH,
  /** 続けて失敗したため、ログインを止めている（BR9.1）。 */
  LOGIN_STOPPED,
  /** 出荷日が今日以降の受注済の受注があるので、個人情報を消せない。detail に注文番号を入れる（BR33.1、BR34.2）。 */
  OPEN_ORDER_EXISTS,
  /** 有効なスタッフが 0 人になるので、停止できない（BR31.3）。 */
  LAST_ACTIVE_STAFF
}
