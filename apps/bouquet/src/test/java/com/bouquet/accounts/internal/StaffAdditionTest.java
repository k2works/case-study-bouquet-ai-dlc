package com.bouquet.accounts.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.parts.NewStaff;
import com.bouquet.accounts.parts.OperatorCheck;
import com.bouquet.accounts.parts.Requirement;
import com.bouquet.accounts.parts.StaffAdministration;
import com.bouquet.accounts.screen.AccountsScreen;
import com.bouquet.accounts.screen.Credentials;
import com.bouquet.accounts.screen.LoginTicket;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.Concurrently;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestAccounts;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** スタッフの追加を確かめます（BR31.1、BR30.3、BR33.3）。パスワードは、例用の値だけを使います。 */
@Tag("u7")
class StaffAdditionTest extends DatabaseTest {

  private static final String PASSWORD = "reiyou-no-aikotoba-1";

  @Autowired private StaffAdministration administration;
  @Autowired private AccountsScreen accounts;
  @Autowired private OperatorCheck operatorCheck;
  @Autowired private TestAccounts testAccounts;

  @Test
  void 追加したスタッフは有効で_すぐログインでき_付けた役割の機能だけを使える() {
    Result<Long> added =
        administration.add(staff("例 花子", "hanako@example.com", Set.of(Role.FLORIST)));

    assertThat(added).isInstanceOf(Result.Ok.class);
    assertThat(jdbc.queryForObject("select active from accounts.staff_member", Boolean.class))
        .isTrue();
    assertThat(jdbc.queryForList("select role from accounts.staff_role", String.class))
        .containsExactly("FLORIST");
    SessionToken token =
        ((Result.Ok<LoginTicket>)
                accounts.loginStaff(
                    SessionToken.NONE, new Credentials("hanako@example.com", PASSWORD)))
            .value()
            .token();
    assertThat(operatorCheck.check(token, Requirement.staff(Role.FLORIST)))
        .isInstanceOf(Result.Ok.class);
    assertThat(operatorCheck.check(token, Requirement.staff(Role.PURCHASER)))
        .isEqualTo(Result.refused(RefusalReason.ROLE_MISSING));
  }

  @Test
  void パスワードは_元に戻せない形で保存し_メールアドレスは小文字にそろえる() {
    administration.add(staff("例 花子", "  Hanako@Example.COM ", Set.of(Role.FLORIST)));

    assertThat(jdbc.queryForObject("select password_hash from accounts.staff_member", String.class))
        .startsWith("$argon2id$")
        .doesNotContain(PASSWORD);
    assertThat(jdbc.queryForObject("select email from accounts.staff_member", String.class))
        .isEqualTo("hanako@example.com");
  }

  @Test
  void 同じ役割を重ねても_1_つにまとめ_複数の役割を付けられる() {
    administration.add(staff("例 花子", "hanako@example.com", Set.of(Role.FLORIST, Role.ORDER_CLERK)));

    assertThat(jdbc.queryForList("select role from accounts.staff_role", String.class))
        .containsExactlyInAnyOrder("FLORIST", "ORDER_CLERK");
  }

  @Test
  void スタッフのメールアドレスが重なると_大文字と空白が違っても断り_何も保存しない() {
    testAccounts.staff("hanako@example.com", Role.FLORIST);

    Result<Long> result =
        administration.add(staff("例 花子", " HANAKO@example.com ", Set.of(Role.FLORIST)));

    assertThat(result)
        .isEqualTo(Result.invalid(List.of(new FieldError("email", FieldReason.DUPLICATE))));
    assertThat(countOf("accounts.staff_member")).isEqualTo(1);
  }

  @Test
  void 得意先のメールアドレスと重なっていても_追加できる() {
    testAccounts.customer("例 太郎", "taro@example.com");

    assertThat(administration.add(staff("例 太郎", "taro@example.com", Set.of(Role.ORDER_CLERK))))
        .isInstanceOf(Result.Ok.class);
  }

  @Test
  void 誤りは_最初の_1_件で止めず_欄の順にすべて返す() {
    Result<Long> result =
        administration.add(new NewStaff("  ", "not-an-email", Set.of(), "short".toCharArray()));

    assertThat(result)
        .isEqualTo(
            Result.invalid(
                List.of(
                    new FieldError("name", FieldReason.EMPTY),
                    new FieldError("email", FieldReason.FORMAT),
                    new FieldError("roles", FieldReason.EMPTY),
                    new FieldError("password", FieldReason.TOO_SHORT))));
    assertThat(countOf("accounts.staff_member")).isZero();
  }

  @Test
  void 長すぎる値を断り_消した会員の形のメールアドレスも断る() {
    Result<Long> result =
        administration.add(
            new NewStaff(
                "花".repeat(101),
                "someone@erased.invalid",
                Set.of(Role.FLORIST),
                "あ".repeat(129).toCharArray()));

    assertThat(result)
        .isEqualTo(
            Result.invalid(
                List.of(
                    new FieldError("name", null, FieldReason.TOO_LONG, "101"),
                    new FieldError("email", FieldReason.FORMAT),
                    new FieldError("password", null, FieldReason.TOO_LONG, "129"))));
    assertThat(countOf("accounts.staff_member")).isZero();
  }

  @Test
  void 受け取ったパスワードの配列は_保存用の値を作った後に_0_で埋める() {
    char[] password = PASSWORD.toCharArray();

    administration.add(new NewStaff("例 花子", "hanako@example.com", Set.of(Role.FLORIST), password));

    assertThat(password).containsOnly('\0');
  }

  @Test
  void 追加の入力の文字には_パスワードも名前も出ない() {
    NewStaff staff = staff("例 花子", "hanako@example.com", Set.of(Role.FLORIST));

    assertThat(staff.toString()).doesNotContain(PASSWORD, "花子", "hanako");
  }

  @Test
  void 同じメールアドレスの追加が同時に来ても_1_人だけ追加し_残りは重なりとして断る() throws Exception {
    AtomicInteger number = new AtomicInteger();

    List<Result<Long>> results =
        Concurrently.run(
            4,
            () ->
                administration.add(
                    staff(
                        "例 花子" + number.incrementAndGet(),
                        "hanako@example.com",
                        Set.of(Role.FLORIST))));

    assertThat(results).filteredOn(result -> result instanceof Result.Ok).hasSize(1);
    assertThat(results)
        .filteredOn(result -> !(result instanceof Result.Ok))
        .containsOnly(Result.invalid(List.of(new FieldError("email", FieldReason.DUPLICATE))));
    assertThat(countOf("accounts.staff_member")).isEqualTo(1);
  }

  private static NewStaff staff(String name, String email, Set<Role> roles) {
    return new NewStaff(name, email, roles, PASSWORD.toCharArray());
  }
}
