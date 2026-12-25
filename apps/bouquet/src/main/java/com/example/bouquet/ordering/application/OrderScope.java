package com.example.bouquet.ordering.application;

/** 一覧に入れる受注の範囲（CT5）。 */
public enum OrderScope {
  /** 出荷日が今日以降の受注。 */
  UPCOMING,
  /** 出荷日が昨日までの受注（since U5）。 */
  PAST
}
