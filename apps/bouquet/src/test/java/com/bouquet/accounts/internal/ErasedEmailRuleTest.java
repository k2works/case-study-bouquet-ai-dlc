package com.bouquet.accounts.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.screen.AccountsScreen;
import com.bouquet.accounts.screen.CustomerRegistration;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestAccounts;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

/** 消した会員のメールアドレスの形を、会員登録に使わせないことを確かめます（BR33.3）。スタッフの追加の分は、追加の入口のテストで確かめます。 */
@Tag("u7")
class ErasedEmailRuleTest extends DatabaseTest {

  @Autowired private AccountsScreen accounts;
  @Autowired private TestAccounts testAccounts;

  @ParameterizedTest
  @ValueSource(
      strings = {"erased-1@erased.invalid", "taro@erased.invalid", " Taro@ERASED.invalid "})
  void 消した会員の形のメールアドレスは_形の誤りとして断り_何も保存しない(String email) {
    Result<?> result =
        accounts.registerCustomer(SessionToken.NONE, testAccounts.registration("例 太郎", email));

    assertThat(result)
        .isEqualTo(Result.invalid(List.of(new FieldError("email", FieldReason.FORMAT))));
    assertThat(countOf("accounts.customer")).isZero();
  }

  @Test
  void ほかの形のメールアドレスは_これまでどおり登録できる() {
    CustomerRegistration registration =
        testAccounts.registration("例 太郎", "taro@erased.invalid.example.com");

    assertThat(accounts.registerCustomer(SessionToken.NONE, registration))
        .isInstanceOf(Result.Ok.class);
  }
}
