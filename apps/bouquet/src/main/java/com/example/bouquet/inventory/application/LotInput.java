package com.example.bouquet.inventory.application;

/**
 * 在庫の入力に渡す行（CT7）。日付も数も、届いた文字のまま渡す（SD4）。
 *
 * @param arrivedOn 入荷日
 * @param quantity 残りの本数
 */
public record LotInput(String arrivedOn, String quantity) {}
