package bouquet.ordering;

import java.time.LocalDate;

/** 出荷日を過ぎても、出荷も出荷できずも記録されていない受注（S2 の知らせ）。 */
public record UnrecordedShipment(String orderNumber, LocalDate shipDate, String status) {}
