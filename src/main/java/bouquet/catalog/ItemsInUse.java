package bouquet.catalog;

/**
 * 仕入先を使っている、停止していない単品。supplier-in-use の details に入れる（BR8.2）。
 *
 * @param itemCode 単品コードの順で初めの 1 つ
 * @param others ほかの種類の数
 */
public record ItemsInUse(String itemCode, String itemName, int others) {}
