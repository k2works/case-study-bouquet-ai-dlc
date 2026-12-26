package com.example.bouquet.stock.domain.model.itemstock;

import com.example.bouquet.stock.domain.model.DomainViolation;
import com.example.bouquet.stock.domain.model.disposal.Disposal;
import com.example.bouquet.stock.domain.model.disposal.DisposalReason;
import com.example.bouquet.stock.domain.model.expectedarrival.ExpectedArrival;
import com.example.bouquet.stock.domain.model.lot.Lot;
import com.example.bouquet.stock.domain.model.reservation.Reservation;
import com.example.bouquet.stock.domain.model.simulation.LotSnapshot;
import com.example.bouquet.stock.domain.model.simulation.Projection;
import com.example.bouquet.stock.domain.model.simulation.ReservationSnapshot;
import com.example.bouquet.stock.domain.model.simulation.StockSimulation;
import org.jmolecules.ddd.annotation.AggregateRoot;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Collections;
import java.util.List;

/**
 * 単品の在庫計画
 *
 * <p>単品ごとの集約。ロット・入荷予定・確保・廃棄を持つ。確保できるのは、その確保を加えた全期間の計画を
 * シミュレーションで最後まで流して、どの日も成り立つときだけ（ADR-0003）。入荷と廃棄は現実を記録するので、
 * 確保が不足に転じても拒否しない。
 */
@AggregateRoot
public class ItemStock {

    private static final StockSimulation SIMULATION = new StockSimulation();

    private final ItemStockId id;
    private final long version;
    private final List<Lot> lots;
    private final List<ExpectedArrival> expectedArrivals;
    private final List<Reservation> reservations;
    private final List<Disposal> disposals;

    private ItemStock(ItemStockId id, long version, List<Lot> lots, List<ExpectedArrival> expectedArrivals,
                      List<Reservation> reservations, List<Disposal> disposals) {
        this.id = id;
        this.version = version;
        this.lots = new ArrayList<>(lots);
        this.expectedArrivals = new ArrayList<>(expectedArrivals);
        this.reservations = new ArrayList<>(reservations);
        this.disposals = new ArrayList<>(disposals);
    }

    /** 何も持たない在庫計画を作る（単品に最初の在庫の操作が来たときに作る）。 */
    public static ItemStock empty(ItemStockId id) {
        return new ItemStock(id, 0, List.of(), List.of(), List.of(), List.of());
    }

    /** 保存済みの状態から復元する。 */
    public static ItemStock restore(ItemStockId id, long version, List<Lot> lots,
                                    List<ExpectedArrival> expectedArrivals, List<Reservation> reservations,
                                    List<Disposal> disposals) {
        return new ItemStock(id, version, lots, expectedArrivals, reservations, disposals);
    }

    /** 出荷日に数量を確保できるかを、全期間の計画で判定し、できれば確保する。拒否のときは状態を変えない。 */
    public ReserveResult reserve(long orderId, LocalDate shipDate, int quantity, LocalDate today) {
        requireNotPast(shipDate, today);
        if (findReservation(orderId) != null) {
            throw new DomainViolation("orderId", "この受注の確保はすでにあります");
        }
        Reservation reservation = new Reservation(orderId, shipDate, quantity);
        List<Reservation> candidate = new ArrayList<>(reservations);
        candidate.add(reservation);
        Projection projection = simulate(candidate, today, null);
        if (!projection.holds()) {
            return new ReserveResult.Rejected(projection.shortageDates().getFirst());
        }
        reservations.add(reservation);
        return new ReserveResult.Accepted();
    }

    /** 受注の確保を解放する。なければ何もしない。 */
    public void release(long orderId) {
        reservations.removeIf(r -> r.orderId() == orderId);
    }

    /** 受注の確保を新しい出荷日へ移す。自分の確保を除いて判定し、拒否のときは元のままにする。 */
    public ReserveResult move(long orderId, LocalDate newShipDate, LocalDate today) {
        requireNotPast(newShipDate, today);
        Reservation current = findReservation(orderId);
        if (current == null) {
            throw new DomainViolation("orderId", "この受注の確保はありません");
        }
        List<Reservation> candidate = new ArrayList<>(reservations);
        candidate.remove(current);
        candidate.add(current.movedTo(newShipDate));
        Projection projection = simulate(candidate, today, null);
        if (!projection.holds()) {
            return new ReserveResult.Rejected(projection.shortageDates().getFirst());
        }
        reservations.remove(current);
        reservations.add(current.movedTo(newShipDate));
        return new ReserveResult.Accepted();
    }

    /** 今日使えるロットの合計。入荷日が今日以前で、期限が今日以降のロット。 */
    public int usableQuantity(LocalDate today) {
        return lots.stream().filter(l -> isUsable(l, today)).mapToInt(Lot::quantity).sum();
    }

    private static boolean isUsable(Lot lot, LocalDate today) {
        return lot.quantity() > 0 && !lot.arrivalDate().isAfter(today) && !lot.expiryDate().isBefore(today);
    }

    /**
     * 出荷で消し込む。受注の確保の数量だけ、今日使えるロットから品質維持期限の近い順に減らし、確保を消す。
     *
     * <p>使えるロットは、入荷日が今日以前で、期限が今日以降のもの。足りなければ何も変えず、足りない数を返す。
     */
    public ConsumeResult consume(long orderId, LocalDate today) {
        Reservation reservation = findReservation(orderId);
        if (reservation == null) {
            throw new DomainViolation("orderId", "この受注の確保はありません");
        }
        List<Integer> usable = new ArrayList<>();
        for (int i = 0; i < lots.size(); i++) {
            Lot lot = lots.get(i);
            if (isUsable(lot, today)) {
                usable.add(i);
            }
        }
        int available = usable.stream().mapToInt(i -> lots.get(i).quantity()).sum();
        if (available < reservation.quantity()) {
            return new ConsumeResult.Insufficient(available, reservation.quantity());
        }
        usable.sort(Comparator.comparing((Integer i) -> lots.get(i).expiryDate())
                .thenComparing(i -> lots.get(i).arrivalDate()).thenComparing(i -> i));
        int remaining = reservation.quantity();
        for (int i : usable) {
            if (remaining == 0) {
                break;
            }
            int taken = Math.min(remaining, lots.get(i).quantity());
            lots.set(i, lots.get(i).reduce(taken));
            remaining -= taken;
        }
        reservations.remove(reservation);
        return new ConsumeResult.Consumed();
    }

    /** 発注済の入荷予定を登録する。 */
    public void registerExpectedArrival(long purchaseOrderId, LocalDate expectedDate, int quantity,
                                        int shelfLifeDays) {
        if (expectedArrivals.stream().anyMatch(e -> e.purchaseOrderId() == purchaseOrderId)) {
            throw new DomainViolation("purchaseOrderId", "この発注の入荷予定はすでにあります");
        }
        expectedArrivals.add(new ExpectedArrival(purchaseOrderId, expectedDate, quantity, shelfLifeDays));
    }

    /**
     * 入荷予定の品質維持期限を、単品の現在の品質維持日数で数え直す（US-02）。
     *
     * <p>入荷の登録は入荷時の単品の値で期限を決めるため、入荷予定も現在の値で数えて、在庫推移の期限と実際のロットの
     * 期限を一致させる。すでにあるロットの期限は入荷の時点で確定しており、変わらない（ADR-0003）。
     */
    public void alignExpectedArrivals(int shelfLifeDays) {
        expectedArrivals.replaceAll(e ->
                new ExpectedArrival(e.purchaseOrderId(), e.expectedDate(), e.quantity(), shelfLifeDays));
    }

    /** 入荷を受け入れる。入荷予定を実績のロットに置き換える。確保が不足に転じても拒否しない。 */
    public void receive(long purchaseOrderId, LocalDate arrivalDate, int quantity, int shelfLifeDays) {
        expectedArrivals.removeIf(e -> e.purchaseOrderId() == purchaseOrderId);
        lots.add(Lot.arrived(arrivalDate, shelfLifeDays, quantity));
    }

    /** ロットを選んで廃棄する。確保が不足に転じても拒否しない。 */
    public void dispose(long lotId, int quantity, DisposalReason reason, String note, LocalDate disposedDate) {
        int index = indexOfLot(lotId);
        if (index < 0) {
            throw new DomainViolation("lotId", "選んだロットがありません");
        }
        Disposal disposal = new Disposal(null, lotId, quantity, reason, note, disposedDate);
        lots.set(index, lots.get(index).reduce(quantity));
        disposals.add(disposal);
    }

    /** 期間の在庫推移を求める。保存しない。 */
    public Projection project(LocalDate from, LocalDate to) {
        return simulate(reservations, from, to);
    }

    /**
     * 受注の確保を除いた、期間の在庫推移を求める（届け日の変更の判断で、その受注を動かしたあとを想定する）。
     * 保存しない。確保は変えない。確保のない受注を除いても、{@link #project} と同じ。
     */
    public Projection projectWithout(long orderId, LocalDate from, LocalDate to) {
        List<Reservation> others = reservations.stream().filter(r -> r.orderId() != orderId).toList();
        return simulate(others, from, to);
    }

    public ItemStockId id() {
        return id;
    }

    public long version() {
        return version;
    }

    public List<Lot> lots() {
        return Collections.unmodifiableList(lots);
    }

    public List<ExpectedArrival> expectedArrivals() {
        return Collections.unmodifiableList(expectedArrivals);
    }

    public List<Reservation> reservations() {
        return Collections.unmodifiableList(reservations);
    }

    public List<Disposal> disposals() {
        return Collections.unmodifiableList(disposals);
    }

    private Projection simulate(List<Reservation> reservationList, LocalDate from, LocalDate to) {
        LocalDate end = to != null ? to : lastReservationDay(reservationList, from);
        List<LotSnapshot> snapshots = new ArrayList<>();
        lots.forEach(l -> snapshots.add(new LotSnapshot(l.arrivalDate(), l.expiryDate(), l.quantity(), false)));
        expectedArrivals.forEach(e ->
                snapshots.add(new LotSnapshot(e.expectedDate(), e.expiryDate(), e.quantity(), true)));
        List<ReservationSnapshot> reservationSnapshots = reservationList.stream()
                .map(r -> new ReservationSnapshot(r.shipDate(), r.quantity())).toList();
        return SIMULATION.simulate(snapshots, reservationSnapshots, from, end);
    }

    private static LocalDate lastReservationDay(List<Reservation> reservationList, LocalDate from) {
        return reservationList.stream().map(Reservation::shipDate).max(LocalDate::compareTo)
                .filter(last -> last.isAfter(from)).orElse(from);
    }

    private static void requireNotPast(LocalDate shipDate, LocalDate today) {
        if (shipDate == null || shipDate.isBefore(today)) {
            throw new DomainViolation("shipDate", "出荷日は今日以降にしてください");
        }
    }

    private Reservation findReservation(long orderId) {
        return reservations.stream().filter(r -> r.orderId() == orderId).findFirst().orElse(null);
    }

    private int indexOfLot(long lotId) {
        for (int i = 0; i < lots.size(); i++) {
            if (lots.get(i).id() != null && lots.get(i).id() == lotId) {
                return i;
            }
        }
        return -1;
    }
}
