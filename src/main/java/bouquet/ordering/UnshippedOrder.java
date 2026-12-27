package bouquet.ordering;

/**
 * 出荷前の受注の注文番号と状態。個人情報を消すかの確かめに使う。
 *
 * @param status 受付済み（accepted）か結束済み（bundled）
 */
public record UnshippedOrder(String orderNumber, String status) {}
