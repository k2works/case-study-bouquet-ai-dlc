package bouquet.stockplanning;

import java.time.LocalDate;

/** ある日にある単品を使う、受注 1 件の番号。 */
record OrderUse(String itemCode, LocalDate shipDate, String orderNumber) {}
