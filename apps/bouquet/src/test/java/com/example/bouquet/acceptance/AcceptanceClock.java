package com.example.bouquet.acceptance;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * 受入テストの時計
 *
 * <p>シナリオの「今日は 2026-06-01 である」で、今日を指定する。指定がなければ実時間を返す。
 */
public class AcceptanceClock extends Clock {

    private final ZoneId zone;
    private volatile Instant fixed;

    public AcceptanceClock(ZoneId zone) {
        this.zone = zone;
    }

    public void setToday(LocalDate date) {
        this.fixed = date.atStartOfDay(zone).toInstant();
    }

    public LocalDate today() {
        return LocalDate.now(this);
    }

    public void reset() {
        this.fixed = null;
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId newZone) {
        AcceptanceClock copy = new AcceptanceClock(newZone);
        copy.fixed = fixed;
        return copy;
    }

    @Override
    public Instant instant() {
        Instant value = fixed;
        return value != null ? value : Instant.now();
    }
}
