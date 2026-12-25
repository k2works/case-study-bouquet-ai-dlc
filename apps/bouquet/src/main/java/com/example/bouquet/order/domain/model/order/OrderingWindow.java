package com.example.bouquet.order.domain.model.order;

import org.jmolecules.ddd.annotation.ValueObject;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 受付の締め
 *
 * <p>締め時刻の前なら出荷日が当日の注文を受け付け、締め時刻から後は出荷日が翌日以降の注文だけを受け付ける（論点 8）。
 * 時刻は店の現地時刻で数える。
 */
@ValueObject
public record OrderingWindow(LocalTime cutoff) {

    /** 受け付けられる最も早い出荷日。 */
    public LocalDate earliestShipDate(LocalDateTime now) {
        return now.toLocalTime().isBefore(cutoff) ? now.toLocalDate() : now.toLocalDate().plusDays(1);
    }
}
