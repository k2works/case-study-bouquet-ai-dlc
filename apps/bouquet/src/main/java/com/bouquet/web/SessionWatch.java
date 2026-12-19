package com.bouquet.web;

import com.bouquet.accounts.screen.SessionExpiry;

/**
 * 画面の JavaScript が、ログインの期限を知らせるために使う値です（BR10.3〜BR10.6）。
 *
 * @param secondsUntilWarning 知らせるまでの残りの秒の数
 * @param secondsUntilExpiry 期限までの残りの秒の数
 * @param expiredAddress 期限が切れたときに移る先
 * @param signedOutAddress ログインが消えていたときに移る先
 */
public record SessionWatch(
    long secondsUntilWarning,
    long secondsUntilExpiry,
    String expiredAddress,
    String signedOutAddress) {

  /** 移る先は、ここで決めておきます。JavaScript は、戻り先を作りません。 */
  public static SessionWatch of(
      SessionExpiry expiry, ReturnAddresses returns, ReturnAddress returnAddress) {
    return new SessionWatch(
        expiry.secondsUntilWarning(),
        expiry.secondsUntilExpiry(),
        returns.login(returnAddress, LoginNotice.EXPIRED),
        returns.login(returnAddress, null));
  }
}
