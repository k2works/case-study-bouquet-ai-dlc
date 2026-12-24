package com.bouquet.accounts.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.parts.AccountRecovery;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.Result;
import com.bouquet.testing.DatabaseTest;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** 得意先の本人の照合を確かめます（BR32.2）。氏名と電話番号は、例用の値だけを使います。 */
@Tag("u7")
@ExtendWith(OutputCaptureExtension.class)
class CustomerVerificationTest extends DatabaseTest {

  @Autowired private AccountRecovery recovery;

  @BeforeEach
  void 得意先を登録する() {
    jdbc.update(
        """
        insert into accounts.customer (name, email, phone, password_hash)
        values ('例 太郎', 'taro@example.com', '090-1234-5678', 'x')
        """);
  }

  @Test
  void 氏名と電話番号が登録のとおりなら_一致したと返し_何も変えない() {
    String before = rows();

    assertThat(recovery.verifyCustomer("taro@example.com", "例 太郎", "090-1234-5678"))
        .isEqualTo(Result.ok(true));

    assertThat(rows()).isEqualTo(before);
  }

  @Test
  void 全角と半角の違いと_電話番号のハイフンと空白は_そろえて比べる() {
    assertThat(recovery.verifyCustomer(" TARO@example.com ", "  例　太郎 ", "０９０ 1234　5678"))
        .isEqualTo(Result.ok(true));
    assertThat(recovery.verifyCustomer("taro@example.com", "例 太郎", "09012345678"))
        .isEqualTo(Result.ok(true));
  }

  @Test
  void 氏名の違い_電話番号の違い_登録なしは_どれも同じ一致しないを返す() {
    Result<Boolean> noMatch = Result.ok(false);

    assertThat(recovery.verifyCustomer("taro@example.com", "例 次郎", "090-1234-5678"))
        .isEqualTo(noMatch);
    assertThat(recovery.verifyCustomer("taro@example.com", "例 太郎", "090-1234-0000"))
        .isEqualTo(noMatch);
    assertThat(recovery.verifyCustomer("nobody@example.com", "例 太郎", "090-1234-5678"))
        .isEqualTo(noMatch);
  }

  @Test
  void 消した会員は_消去後の値と同じ入力でも_一致しない() {
    jdbc.update(
        "update accounts.customer set name = '消去済み', email = 'erased-1@erased.invalid',"
            + " phone = '消去済み', password_hash = 'erased'");

    assertThat(recovery.verifyCustomer("taro@example.com", "消去済み", "090-1234-5678"))
        .isEqualTo(Result.ok(false));
    assertThat(recovery.verifyCustomer("erased-1@erased.invalid", "消去済み", "090-1234-5678"))
        .isEqualTo(Result.ok(false));
  }

  @Test
  void 氏名か電話番号が空なら_形の誤りとして断る() {
    assertThat(recovery.verifyCustomer("taro@example.com", "  ", "090-1234-5678"))
        .isEqualTo(Result.invalid(List.of(new FieldError("name", FieldReason.EMPTY))));
    assertThat(recovery.verifyCustomer("taro@example.com", "例 太郎", ""))
        .isEqualTo(Result.invalid(List.of(new FieldError("phone", FieldReason.EMPTY))));
  }

  @Test
  void 登録済みの値は_結果にもログにも出ない(CapturedOutput output) {
    Result<Boolean> result = recovery.verifyCustomer("taro@example.com", "例 次郎", "090-0000-0000");

    assertThat(result.toString()).doesNotContain("太郎", "5678", "taro@example.com");
    assertThat(output).doesNotContain("太郎", "090-1234-5678", "taro@example.com");
  }

  private String rows() {
    return String.join(
        "|",
        jdbc.queryForList(
            "select t::text from accounts.customer t order by customer_id", String.class));
  }
}
