package com.example.bouquet.acceptance;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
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

    /** 日付と時刻（店の現地時刻）で、今を指定する。 */
    public void setNow(LocalDateTime dateTime) {
        this.fixed = dateTime.atZone(zone).toInstant();
    }

    public void setInstant(Instant instant) {
        this.fixed = instant;
    }

    /** 指定された今。指定がなければ null（実時間）。 */
    public Instant fixedInstant() {
        return fixed;
    }

    /** 指定された今を進める。指定がなければ、今の実時間から進める。 */
    public void advance(Duration duration) {
        this.fixed = instant().plus(duration);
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
