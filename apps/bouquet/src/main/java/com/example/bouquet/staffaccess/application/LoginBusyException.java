package com.example.bouquet.staffaccess.application;

/** 名前ごとの区切りに、決めた時間のうちに入れなかった（RD50）。故障として扱い、失敗の数は変えない。 */
public final class LoginBusyException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  LoginBusyException() {
    super("名前ごとの区切りに入れませんでした");
  }
}
