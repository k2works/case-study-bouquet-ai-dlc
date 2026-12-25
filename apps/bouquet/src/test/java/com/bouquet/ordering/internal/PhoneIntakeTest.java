package com.bouquet.ordering.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.ordering.internal.OrderIntake.Checked;
import com.bouquet.ordering.screen.OrderEntry;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.Result;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 電話注文の入力の検査を確かめます（BR38.2、NFR5.46）。 */
@Tag("u8")
class PhoneIntakeTest {

  private static final OrderEntry ORDER =
      new OrderEntry("1", "2026-12-25", "例 花子", "東京都例区例町 1-2-3", "000-0000-0002", null);

  private static Result<Checked> check(String name, String phone, OrderEntry order) {
    return new PhoneIntake(name, phone).check(order);
  }

  private static FieldError error(String field, FieldReason reason, String detail) {
    return new FieldError(field, null, reason, detail);
  }

  @Test
  void 氏名と電話番号を入れれば通り_前後の空白は取り除いて写す() {
    Result<Checked> result = check("　 例 電話子 ", " 000-0000-0101\t", ORDER);

    assertThat(result).isInstanceOf(Result.Ok.class);
    Checked checked = ((Result.Ok<Checked>) result).value();
    assertThat(checked.typed()).isEqualTo(new OrderIntake.Orderer("例 電話子", "000-0000-0101"));
    assertThat(checked.draft().bouquetId()).isEqualTo(1);
  }

  @Test
  void 氏名が空か空白だけなら_EMPTY() {
    for (String blank : new String[] {null, "", "   ", "\u3000 \u00a0"}) {
      assertThat(check(blank, "000-0000-0101", ORDER))
          .as("氏名 %s", blank)
          .isEqualTo(Result.invalid(List.of(new FieldError("orderer.name", FieldReason.EMPTY))));
    }
  }

  @Test
  void 氏名は_100_文字まで通り_101_文字は_TOO_LONG() {
    assertThat(check("あ".repeat(100), "000", ORDER)).isInstanceOf(Result.Ok.class);
    assertThat(check("あ".repeat(101), "000", ORDER))
        .isEqualTo(Result.invalid(List.of(error("orderer.name", FieldReason.TOO_LONG, "101"))));
  }

  @Test
  void 電話番号が空なら_EMPTY_20_文字まで通り_21_文字は_TOO_LONG() {
    assertThat(check("例 電話子", " ", ORDER))
        .isEqualTo(Result.invalid(List.of(new FieldError("orderer.phone", FieldReason.EMPTY))));
    assertThat(check("例 電話子", "0".repeat(20), ORDER)).isInstanceOf(Result.Ok.class);
    assertThat(check("例 電話子", "0".repeat(21), ORDER))
        .isEqualTo(Result.invalid(List.of(error("orderer.phone", FieldReason.TOO_LONG, "21"))));
  }

  @Test
  void 電話番号の形は見ない() {
    assertThat(check("例 電話子", "あとで連絡", ORDER)).isInstanceOf(Result.Ok.class);
  }

  @Test
  void 誤りは_注文した人の欄から先に_すべて欄ごとに返す() {
    OrderEntry broken =
        new OrderEntry("1", "2026-12-25", "", "東京都例区例町 1-2-3", "000", "あ".repeat(201));

    assertThat(check("", "0".repeat(21), broken))
        .isEqualTo(
            Result.invalid(
                List.of(
                    new FieldError("orderer.name", FieldReason.EMPTY),
                    error("orderer.phone", FieldReason.TOO_LONG, "21"),
                    new FieldError("recipientName", FieldReason.EMPTY),
                    error("message", FieldReason.TOO_LONG, "201"))));
  }

  @Test
  void 届け先と花束と届け日の検査は_WEB_の注文と同じ() {
    OrderEntry broken = new OrderEntry("x", "2026-02-30", "", "", "", null);

    Result<?> web = new WebIntake(null).check(broken);
    Result<?> phone = check("例 電話子", "000", broken);

    assertThat(phone).isEqualTo(web);
  }

  @Test
  void 文字にしても_入力の中身は見えない() {
    Result<Checked> result = check("例 電話子", "000-0000-0101", ORDER);

    assertThat(result.toString()).doesNotContain("例 電話子", "000-0000-0101", "東京都");
  }
}
