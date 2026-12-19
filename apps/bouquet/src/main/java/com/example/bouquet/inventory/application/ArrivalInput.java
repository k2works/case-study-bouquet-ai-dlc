package com.example.bouquet.inventory.application;

/**
 * 入荷予定の保存に渡す行（CT7）。日付も数も、届いた文字のまま渡す（SD9）。
 *
 * @param arrivalId 予定の番号。新しい行では空
 * @param expectedOn 入荷する日
 * @param quantity 本数
 */
public record ArrivalInput(String arrivalId, String expectedOn, String quantity) {}
