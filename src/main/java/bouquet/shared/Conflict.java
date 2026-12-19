package bouquet.shared;

import java.time.Instant;

/**
 * 読んだ後に、ほかの人が先に変えていた（K1）。
 *
 * @param changedBy 変えた担当者の ID
 * @param currentValue 今の値
 */
public record Conflict(String changedBy, Instant changedAt, Object currentValue) {}
