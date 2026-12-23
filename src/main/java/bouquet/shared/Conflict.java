package bouquet.shared;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 読んだ後に、ほかの人が先に変えていた（K1）。
 *
 * @param changedBy 変えた担当者の ID。この PC の命令が変えたときは null
 * @param changedAt 変えた時刻。1 つ前の版の仕組みが担当者を変えたときは null
 * @param currentValue 今の値
 */
public record Conflict(
    @Nullable String changedBy, @Nullable Instant changedAt, Object currentValue) {}
