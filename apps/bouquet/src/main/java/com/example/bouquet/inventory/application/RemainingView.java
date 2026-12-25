package com.example.bouquet.inventory.application;

/**
 * 花材の残りの本数（CT7 の getRemaining、clearMaterial）。
 *
 * @param stockQuantity 在庫の本数の合計
 * @param arrivalQuantity 入荷予定の本数の合計。日を過ぎた予定も数える
 */
public record RemainingView(int stockQuantity, int arrivalQuantity) {}
