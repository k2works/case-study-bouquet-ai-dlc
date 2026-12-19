package com.bouquet.accounts.screen;

import java.time.OffsetDateTime;

/**
 * ログインの期限です（契約 C2）。
 *
 * <p>画面には、時刻でなく残りの秒の数を渡します。利用者の機器の時計がずれていても、知らせる時刻が変わらないようにするためです（NFR9.3）。
 *
 * @param expiresAt 期限の日時
 * @param warnAt もうすぐ切れることを知らせる日時
 * @param secondsUntilWarning 知らせるまでの残りの秒の数。過ぎていれば 0
 * @param secondsUntilExpiry 期限までの残りの秒の数
 */
public record SessionExpiry(
    OffsetDateTime expiresAt,
    OffsetDateTime warnAt,
    long secondsUntilWarning,
    long secondsUntilExpiry) {}
