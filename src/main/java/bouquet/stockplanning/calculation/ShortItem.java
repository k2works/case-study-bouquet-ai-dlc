package bouquet.stockplanning.calculation;

/** 足りない単品と、足りない本数。 */
public record ShortItem(String itemCode, int quantity) {}
