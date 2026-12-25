package com.example.bouquet.stock.domain.model.simulation;

import org.jmolecules.ddd.annotation.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 在庫のシミュレーション
 *
 * <p>ステートレスなドメインサービス。日付の順に、その日に使えるロットから確保を期限の近い順に消費して、
 * 日別の在庫予定数・廃棄予定・不足の日を求める（ADR-0003）。確保の判定と在庫推移に共通。
 */
@Service
public final class StockSimulation {

    /**
     * @param from 開始日。これより前の出荷日の確保は、開始日の確保として数える
     * @param to 終了日
     */
    public Projection simulate(List<LotSnapshot> lots, List<ReservationSnapshot> reservations,
                               LocalDate from, LocalDate to) {
        int[] remaining = lots.stream().mapToInt(LotSnapshot::quantity).toArray();
        List<DayProjection> days = new ArrayList<>();
        List<LocalDate> shortages = new ArrayList<>();

        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            int expiring = expiringOn(lots, remaining, day.minusDays(1));
            int arrival = arrivalOn(lots, day);
            int reserved = reservedOn(reservations, day, from);

            int unmet = consume(lots, remaining, day, reserved);
            if (unmet > 0) {
                shortages.add(day);
            }
            days.add(new DayProjection(day, usableRemaining(lots, remaining, day), arrival, reserved, expiring));
        }
        return new Projection(days, shortages);
    }

    private static boolean usableOn(LotSnapshot lot, LocalDate day) {
        return !day.isBefore(lot.availableFrom()) && !day.isAfter(lot.expiryDate());
    }

    private static int consume(List<LotSnapshot> lots, int[] remaining, LocalDate day, int amount) {
        List<Integer> usable = new ArrayList<>();
        for (int i = 0; i < lots.size(); i++) {
            if (usableOn(lots.get(i), day) && remaining[i] > 0) {
                usable.add(i);
            }
        }
        usable.sort(Comparator.comparing((Integer i) -> lots.get(i).expiryDate()).thenComparing(i -> i));
        int need = amount;
        for (int i : usable) {
            int taken = Math.min(need, remaining[i]);
            remaining[i] -= taken;
            need -= taken;
        }
        return need;
    }

    private static int usableRemaining(List<LotSnapshot> lots, int[] remaining, LocalDate day) {
        int total = 0;
        for (int i = 0; i < lots.size(); i++) {
            if (usableOn(lots.get(i), day)) {
                total += remaining[i];
            }
        }
        return total;
    }

    private static int expiringOn(List<LotSnapshot> lots, int[] remaining, LocalDate expiryDay) {
        int total = 0;
        for (int i = 0; i < lots.size(); i++) {
            if (lots.get(i).expiryDate().equals(expiryDay)) {
                total += remaining[i];
            }
        }
        return total;
    }

    private static int arrivalOn(List<LotSnapshot> lots, LocalDate day) {
        return lots.stream().filter(l -> l.expected() && l.availableFrom().equals(day))
                .mapToInt(LotSnapshot::quantity).sum();
    }

    private static int reservedOn(List<ReservationSnapshot> reservations, LocalDate day, LocalDate from) {
        return reservations.stream()
                .filter(r -> r.shipDate().equals(day) || (day.equals(from) && r.shipDate().isBefore(from)))
                .mapToInt(ReservationSnapshot::quantity).sum();
    }
}
