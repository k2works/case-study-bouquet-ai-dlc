package bouquet.purchasing;

/**
 * 発注の前の余りと廃棄の見込み（BR28.1、BR28.2）。保存しない。
 *
 * @param orderedQuantity 発注する本数。人が変えなければ、切り上げた最小の本数
 * @param surplus 余り = 発注する本数 − 必要な本数
 */
public record PurchasePreview(
    int orderedQuantity, int surplus, String surplusText, WasteForecast waste) {}
