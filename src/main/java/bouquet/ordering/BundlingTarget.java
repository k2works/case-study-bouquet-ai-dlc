package bouquet.ordering;

/** 結束か出荷で選んだ受注。画面が読んだときの版を添える。 */
public record BundlingTarget(String orderNumber, int version) {}
