package bouquet.stockplanning.calculation;

import java.util.List;

/** 割り当ての結果。足りず、飛ばした受注と、足りない単品。 */
public record OrderShortfall(String orderNumber, List<ShortItem> shortItems) {}
