package com.bouquet.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 結果の形（契約 C0）を確かめます。 */
@Tag("u1")
class ResultTest {

  @Test
  void 成功なら_次の処理に値を渡す() {
    Result<Integer> result = Result.ok(2).then(value -> Result.ok(value * 5));

    assertThat(result).isEqualTo(Result.ok(10));
  }

  @Test
  void 断られたら_次の処理を動かさず_理由と誤りをそのまま返す() {
    List<FieldError> errors = List.of(new FieldError("name", FieldReason.EMPTY));

    Result<Integer> result =
        Result.<Integer>invalid(errors)
            .then(value -> {
              throw new AssertionError("呼ばれてはいけません");
            });

    assertThat(result).isEqualTo(Result.invalid(errors));
    assertThat(result.refusedFor(RefusalReason.INVALID_INPUT)).isTrue();
    assertThat(result.refusedFor(RefusalReason.NOT_FOUND)).isFalse();
  }

  @Test
  void 故障は_次の処理を動かさず_故障のまま返す() {
    Result<Integer> result = Result.<Integer>failed().map(value -> value + 1);

    assertThat(result).isEqualTo(Result.failed());
  }

  @Test
  void ログインの番号は_文字にしても中身が出ない() {
    assertThat(new SessionToken("himitsu-no-bangou").toString()).doesNotContain("himitsu");
  }
}
