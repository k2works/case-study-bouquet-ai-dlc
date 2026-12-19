package com.example.bouquet.staffaccess.domain;

/** ログイン中の印を作り、保存する形に変換する。 */
public interface SessionIds {

  /** 推測できない印を新しく作る。 */
  String create();

  /** 保存する形に変換する。変換した値から、もとの印には戻せない。 */
  String hash(String sessionId);
}
