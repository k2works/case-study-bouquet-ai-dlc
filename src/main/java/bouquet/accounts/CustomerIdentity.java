package bouquet.accounts;

import bouquet.shared.Actor;

/**
 * 確かめた得意先（K2 の identifyCustomer の出力）。
 *
 * @param actor 操作する得意先
 * @param mustChangePassword 仮のパスワードで入ったため、新しいパスワードを決める（それとログアウトだけを許す）
 */
public record CustomerIdentity(Actor actor, boolean mustChangePassword) {}
