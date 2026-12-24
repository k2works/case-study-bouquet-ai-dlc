package bouquet.ordering;

import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 入力の途中（BR32.1）。確かめに通らない値も、そのまま持つ。得意先 1 人に 1 つだけ。
 *
 * <p>商品が今も注文できるかは、読んだ側が確かめる。ない商品は、未選択として扱う。
 */
public record OrderDraft(
    @Nullable String productCode,
    @Nullable LocalDate deliveryDate,
    String recipientName,
    String recipientAddress,
    String recipientPhone,
    String senderName,
    String message,
    @Nullable Instant updatedAt) {

  /** 何も入っていない下書き。 */
  public static OrderDraft empty() {
    return new OrderDraft(null, null, "", "", "", "", "", null);
  }
}
