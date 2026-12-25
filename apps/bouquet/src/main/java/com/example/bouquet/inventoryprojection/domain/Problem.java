package com.example.bouquet.inventoryprojection.domain;

/** 期間の中の困りごと。書いた順に、一覧の上に並べる（BR16.1）。 */
enum Problem {
  /** 不足する日がある。廃棄もあるときは、こちらに入れる。 */
  SHORTAGE,
  /** 廃棄する日がある。 */
  DISCARD,
  /** どちらもない。期限切れだけの花材と、在庫が未入力の花材も含む。 */
  NONE
}
