package bouquet.ordering;

import java.util.List;

/**
 * 今日の作業（S2）に出す、結束と出荷の知らせの材料。1 回の読み取りで作る。
 *
 * @param unrecordedTotal 出荷の記録がない受注の全部の数
 * @param unrecorded そのうち 10 件まで
 * @param openToday 出荷日が今日で、まだ終わっていない受注（受付済みと結束済み）の数
 */
public record ShipmentSummary(
    int unrecordedTotal, List<UnrecordedShipment> unrecorded, int openToday) {}
