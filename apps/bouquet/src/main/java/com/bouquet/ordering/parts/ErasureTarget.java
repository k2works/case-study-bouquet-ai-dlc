package com.bouquet.ordering.parts;

/** 受注の個人情報を消すときの、消す相手です（BR33.3）。 */
public enum ErasureTarget {
  /** 届け先の氏名、住所、電話番号と、メッセージ。 */
  RECIPIENT,
  /** 注文者の氏名と電話番号。 */
  ORDERER,
  /** 届け先と注文者の、どちらも。 */
  BOTH
}
