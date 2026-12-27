package bouquet.privacy;

/**
 * 止まった求めの続きの結果。件数だけ。
 *
 * @param attempted 続きを行った求めの数
 * @param succeeded 終えた数
 * @param failed 終えられず、求めが残った数
 */
public record Resumption(int attempted, int succeeded, int failed) {}
