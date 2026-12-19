package bouquet.accounts;

import bouquet.shared.Secret;

/**
 * ログインできたこと。
 *
 * @param sessionToken 機器に渡す値。保存場所には残さない
 * @param mustChangePassword 仮のパスワードで入ったため、新しいパスワードを決める
 */
public record LoginGrant(Secret sessionToken, boolean mustChangePassword) {}
