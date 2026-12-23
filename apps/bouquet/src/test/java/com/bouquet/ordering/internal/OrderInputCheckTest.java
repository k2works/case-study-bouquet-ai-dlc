package com.bouquet.ordering.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.ordering.screen.OrderDraft;
import com.bouquet.ordering.screen.OrderEntry;
import com.bouquet.ordering.screen.Recipient;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.Result;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 注文の入力の検査を確かめます。欄の境目と、誤りを 1 度にすべて返すことです（BR17.2、NFR5.24）。 */
@Tag("u4")
class OrderInputCheckTest {

  private static OrderEntry entry(String name, String address, String phone, String message) {
    return new OrderEntry("3", "2026-12-25", name, address, phone, message);
  }

  @Test
  void お届けメッセージは_200_文字まで通り_201_文字は今の文字数を添えて断る() {
    assertThat(OrderInputCheck.draft(entry("花子", "住所", "000", "花".repeat(200))))
        .isInstanceOf(Result.Ok.class);

    assertThat(OrderInputCheck.draft(entry("花子", "住所", "000", "花".repeat(201))))
        .isEqualTo(
            Result.invalid(List.of(new FieldError("message", null, FieldReason.TOO_LONG, "201"))));
  }

  @Test
  void メッセージは省けて_空白だけなら_ないものとして扱う() {
    assertThat(OrderInputCheck.draft(entry("花子", "住所", "000", " \r\n ")))
        .isEqualTo(
            Result.ok(
                new OrderDraft(
                    3, LocalDate.of(2026, 12, 25), new Recipient("花子", "住所", "000"), null)));
  }

  @ParameterizedTest
  @CsvSource({"recipientName,100", "recipientAddress,200", "recipientPhone,20"})
  void 届け先の欄は_上限まで通り_1_文字超えると断る(String field, int max) {
    OrderEntry atLimit =
        switch (field) {
          case "recipientName" -> entry("花".repeat(max), "住所", "000", null);
          case "recipientAddress" -> entry("花子", "花".repeat(max), "000", null);
          default -> entry("花子", "住所", "0".repeat(max), null);
        };
    OrderEntry over =
        switch (field) {
          case "recipientName" -> entry("花".repeat(max + 1), "住所", "000", null);
          case "recipientAddress" -> entry("花子", "花".repeat(max + 1), "000", null);
          default -> entry("花子", "住所", "0".repeat(max + 1), null);
        };

    assertThat(OrderInputCheck.draft(atLimit)).isInstanceOf(Result.Ok.class);
    assertThat(OrderInputCheck.draft(over))
        .isEqualTo(
            Result.invalid(
                List.of(new FieldError(field, null, FieldReason.TOO_LONG, "" + (max + 1)))));
  }

  @Test
  void 空の欄と日付の誤りと長すぎるメッセージを_1_度にすべて返す() {
    OrderEntry broken = new OrderEntry("3", "", " ", "", "\u3000", "花".repeat(201));

    assertThat(OrderInputCheck.draft(broken))
        .isEqualTo(
            Result.invalid(
                List.of(
                    new FieldError("deliveryDate", FieldReason.EMPTY),
                    new FieldError("recipientName", FieldReason.EMPTY),
                    new FieldError("recipientAddress", FieldReason.EMPTY),
                    new FieldError("recipientPhone", FieldReason.EMPTY),
                    new FieldError("message", null, FieldReason.TOO_LONG, "201"))));
  }

  @Test
  void 存在しない日付は_形の誤りとして断る() {
    assertThat(OrderInputCheck.draft(new OrderEntry("3", "2026-02-30", "花子", "住所", "000", null)))
        .isEqualTo(Result.invalid(List.of(new FieldError("deliveryDate", FieldReason.FORMAT))));
  }
}
