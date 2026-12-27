package bouquet.staffweb;

import bouquet.privacy.calculation.ErasureLimits;

/**
 * 個人情報を消す画面の言葉（S9、NFR15.10）。画面に出す固定の言葉は、ここ 1 か所に置く。個人情報を含まない。
 *
 * <p>消去済みの表示（{@link #ERASED}）は、C4、S6、S7、S9、S11 が同じ言葉を使う。
 */
final class PrivacyMessages {
  /** 消去済みの印（得意先、受注の表示）。 */
  static final String ERASED = "個人情報は消去済みです";

  /** 一覧の氏名の代わり。 */
  static final String ERASED_SHORT = "消去済み";

  static final String COMPLETED = "個人情報を消しました。";
  static final String RESUMED = "止まっていた消去を、最後まで行いました。";
  static final String RESUME_NOTHING = "続ける消去はありませんでした。得意先の状態を確かめてください。";
  static final String ALREADY_ERASED = "この得意先の個人情報は、すでに消してあります。";
  static final String IN_PROGRESS = "同じ得意先の別の消去が進んでいます。しばらくしてから、もう一度確かめてください。";
  static final String INTERRUPTED = "途中で止まりました。得意先は、終わるまでログインできません。画面の上の「もう一度行う」から続けてください。";
  static final String LEDGER_UNAVAILABLE = "求めの記録を書けないため、消せませんでした。手元の命令 status で、記録の置き場所を確かめてください。";
  static final String CHANGED_BY_OTHER = "ほかの人が先に変更しました。検索し直して、もう一度お試しください。";
  static final String BUSY = "ただいま混み合っているため、消せませんでした。しばらくしてから、もう一度お試しください。";
  static final String SUSPENDED = "確定の途中の処理が終わらなかったため、消しませんでした。しばらくしてから、もう一度お試しください。";
  static final String UNSHIPPED = "出荷前の受注があるため、個人情報は消せません。出荷するか取り消してから、もう一度行ってください。";
  static final String STALLED_HEADING = "途中で止まっている消去";
  static final String STALLED_NOTE = "得意先は、終わるまでログインできません。";
  static final String RESUME_LABEL = "もう一度行う";
  static final String ACTION_LABEL = "個人情報を消す";
  static final String EXECUTE_LABEL = "個人情報を消す（元に戻せません）";

  static final String WILL_VANISH = "消えるもの: 氏名、メールアドレス、パスワード、受注の届け先、贈り主、メッセージ、それらを含む操作の記録の個人情報。";
  static final String WILL_REMAIN = "残るもの: 注文番号、商品、金額、日付、状態、操作の記録のそのほか（個人情報を除く）。";
  static final String IRREVERSIBLE = "消した個人情報は、元に戻せません。控え（バックアップ）には、最長 30 日残ります。ログイン中の端末も終わります。";

  private PrivacyMessages() {}

  static String tooManyOrders() {
    return "この得意先は受注が %d 件を超えているため、画面からは消せません。担当の人に相談してください。".formatted(ErasureLimits.MAX_ORDERS);
  }
}
