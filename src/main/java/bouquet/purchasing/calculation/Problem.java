package bouquet.purchasing.calculation;

/**
 * 入力の誤りの 1 つ。保存を知らない部分の、確かめの結果。
 *
 * @param field 項目の名前
 * @param message 直し方
 */
public record Problem(String field, String message) {}
