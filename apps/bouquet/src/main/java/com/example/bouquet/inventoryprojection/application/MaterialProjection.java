package com.example.bouquet.inventoryprojection.application;

import com.example.bouquet.inventoryprojection.domain.DayForecast;
import com.example.bouquet.inventoryprojection.domain.Lot;
import com.example.bouquet.inventoryprojection.domain.RemainingLot;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * 1 つの花材の在庫推移（CT8）。
 *
 * @param materialId 花材の番号
 * @param name 花材名
 * @param countedAt 在庫を入力した日時。在庫が未入力なら空
 * @param stale 入力が古いか。在庫を最後に入力した日が今日でない
 * @param days 今日からの日ごとの本数。日を飛ばさない
 * @param expired 期限切れの本数。在庫が未入力なら空
 * @param unconfirmedArrivals 入荷の確認待ち。日の早い順で、同じ日は足した順
 * @param lots 入荷分の内訳。入荷日の早い順で、同じ日は現在の在庫が先
 */
public record MaterialProjection(
    String materialId,
    String name,
    Optional<OffsetDateTime> countedAt,
    boolean stale,
    List<DayFigure> days,
    OptionalLong expired,
    List<UnconfirmedArrival> unconfirmedArrivals,
    List<LotFigure> lots) {

  /**
   * 1 日の本数。在庫が未入力なら、出庫予定のほかは空にする。0 では埋めない（BR15.6）。
   *
   * @param date 日付
   * @param demand 出庫予定
   * @param arrival 入荷予定
   * @param discard 廃棄予定
   * @param available 1 日の終わりの見込み。不足があれば 0
   * @param shortage 不足。前の日からの持ち越しを含む
   */
  public record DayFigure(
      LocalDate date,
      long demand,
      OptionalLong arrival,
      OptionalLong discard,
      OptionalLong available,
      OptionalLong shortage) {

    static DayFigure of(DayForecast day) {
      return new DayFigure(
          day.date(), day.demand(), day.arrival(), day.discard(), day.available(), day.shortage());
    }
  }

  /**
   * 日を過ぎても「入荷した」を押していない予定の 1 行。
   *
   * @param expectedOn 入荷する日
   * @param quantity 本数
   */
  public record UnconfirmedArrival(LocalDate expectedOn, long quantity) {

    static UnconfirmedArrival of(Lot arrival) {
      return new UnconfirmedArrival(arrival.arrivedOn(), arrival.quantity());
    }
  }

  /**
   * 入荷分ごとの本数と期限。
   *
   * @param source 現在の在庫か、入荷予定か
   * @param arrivedOn 入荷日
   * @param quantity 現在の在庫は、今日の朝の時点で残っているはずの本数。入荷予定は、その日に入荷する本数の合計
   * @param lastUsableDate 使える最後の日
   */
  public record LotFigure(
      Source source, LocalDate arrivedOn, long quantity, LocalDate lastUsableDate) {

    /** 入荷分の種類。 */
    public enum Source {
      /** 現在の在庫。 */
      STOCK,
      /** 入荷予定。 */
      PLANNED
    }

    static LotFigure of(RemainingLot lot) {
      return new LotFigure(
          lot.planned() ? Source.PLANNED : Source.STOCK,
          lot.arrivedOn(),
          lot.quantity(),
          lot.lastUsableDate());
    }
  }

  /** 在庫を入力してあるか。0 本と入力したときも「はい」になる。 */
  public boolean stockEntered() {
    return countedAt.isPresent();
  }
}
