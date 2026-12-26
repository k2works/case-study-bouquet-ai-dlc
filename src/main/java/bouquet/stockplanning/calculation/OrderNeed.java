package bouquet.stockplanning.calculation;

import java.util.List;

/** 割り当ての入力。受注 1 件が使う、単品ごとの本数。 */
public record OrderNeed(String orderNumber, List<ItemNeed> needs) {}
