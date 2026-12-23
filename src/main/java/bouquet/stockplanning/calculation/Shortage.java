package bouquet.stockplanning.calculation;

import java.time.LocalDate;
import java.util.List;

/**
 * 不足（K6）。保存せず、読むたびに決める。
 *
 * @param orderDeadline 不足の日から、単品の発注リードタイムを引いた日
 * @param inTime 今日が orderDeadline 以前なら「はい」
 * @param affectedOrders 間に合わないときだけ、その日にその単品を使う受注の番号。注文番号の順
 */
public record Shortage(
    String itemCode,
    LocalDate date,
    int quantity,
    LocalDate orderDeadline,
    boolean inTime,
    List<String> affectedOrders) {}
