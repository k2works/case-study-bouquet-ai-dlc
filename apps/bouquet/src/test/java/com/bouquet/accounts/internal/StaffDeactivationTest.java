package com.bouquet.accounts.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.parts.OperatorCheck;
import com.bouquet.accounts.parts.Requirement;
import com.bouquet.accounts.parts.StaffAdministration;
import com.bouquet.accounts.screen.AccountsScreen;
import com.bouquet.accounts.screen.Credentials;
import com.bouquet.accounts.screen.LoginTicket;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.Concurrently;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HeldChange;
import com.bouquet.testing.TestAccounts;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** スタッフの停止を確かめます（BR31.2、BR31.3、NFR5.40、NFR8.62）。 */
@Tag("u7")
class StaffDeactivationTest extends DatabaseTest {

  @Autowired private StaffAdministration administration;
  @Autowired private OperatorCheck operatorCheck;
  @Autowired private AccountsScreen accounts;
  @Autowired private TestAccounts testAccounts;

  private Credentials hanako;
  private Credentials jiro;

  @BeforeEach
  void スタッフを_2_人用意する() {
    hanako = testAccounts.staff("hanako@example.com", Role.FLORIST);
    jiro = testAccounts.staff("jiro@example.com", Role.ORDER_CLERK);
  }

  @Test
  void 停止すると_そのスタッフのログインの状態がすべて切れ_ほかのスタッフは変わらない() {
    SessionToken hanakoToken = login("hanako@example.com");
    SessionToken jiroToken = login("jiro@example.com");

    Result<Long> result = administration.deactivate("hanako@example.com");

    assertThat(result).isInstanceOf(Result.Ok.class);
    assertThat(active("hanako@example.com")).isFalse();
    assertThat(active("jiro@example.com")).isTrue();
    assertThat(operatorCheck.check(hanakoToken, Requirement.staff(Role.FLORIST)))
        .isEqualTo(Result.refused(RefusalReason.NOT_LOGGED_IN));
    assertThat(operatorCheck.check(jiroToken, Requirement.staff(Role.ORDER_CLERK)))
        .isInstanceOf(Result.Ok.class);
    assertThat(countOf("accounts.login_session")).isEqualTo(1);
  }

  @Test
  void メールアドレスは_前後の空白と大文字小文字を無視して探す() {
    assertThat(administration.deactivate("  HANAKO@Example.com ")).isInstanceOf(Result.Ok.class);

    assertThat(active("hanako@example.com")).isFalse();
  }

  @Test
  void すでに停止している人は_何も変えずに成功し_最後の_1_人の検査より先に成功する() {
    administration.deactivate("hanako@example.com");
    String before = staffRows();

    assertThat(administration.deactivate("hanako@example.com")).isInstanceOf(Result.Ok.class);
    assertThat(staffRows()).isEqualTo(before);

    jdbc.update("update accounts.staff_member set active = false");
    assertThat(administration.deactivate("jiro@example.com")).isInstanceOf(Result.Ok.class);
  }

  @Test
  void 有効なスタッフの最後の_1_人は停止せず_何も変えない() {
    administration.deactivate("hanako@example.com");
    SessionToken jiroToken = login("jiro@example.com");
    String before = staffRows();

    assertThat(administration.deactivate("jiro@example.com"))
        .isEqualTo(Result.refused(RefusalReason.LAST_ACTIVE_STAFF));

    assertThat(staffRows()).isEqualTo(before);
    assertThat(operatorCheck.check(jiroToken, Requirement.staff(Role.ORDER_CLERK)))
        .isInstanceOf(Result.Ok.class);
  }

  @Test
  void いないスタッフは_見つからないとして断る() {
    assertThat(administration.deactivate("nobody@example.com"))
        .isEqualTo(Result.refused(RefusalReason.NOT_FOUND));
    assertThat(administration.deactivate("")).isEqualTo(Result.refused(RefusalReason.NOT_FOUND));

    assertThat(countOf("accounts.staff_member")).isEqualTo(2);
  }

  @Test
  void ログインの状態を切る途中で失敗したら_停止も取り消される() {
    jdbc.execute(
        """
        create or replace function public.break_delete() returns trigger language plpgsql as
        $$ begin raise exception 'こわしました'; end $$
        """);
    jdbc.execute(
        "create trigger break_delete before delete on accounts.login_session"
            + " for each row execute function public.break_delete()");
    login("hanako@example.com");
    try {
      org.assertj.core.api.Assertions.assertThatThrownBy(
              () -> administration.deactivate("hanako@example.com"))
          .isInstanceOf(RuntimeException.class);
    } finally {
      jdbc.execute("drop trigger break_delete on accounts.login_session");
      jdbc.execute("drop function public.break_delete()");
    }

    assertThat(active("hanako@example.com")).isTrue();
    assertThat(countOf("accounts.login_session")).isEqualTo(1);
  }

  @Test
  void 二人を同時に停止しても_0_人にならず_片方は最後の_1_人として断る() throws Exception {
    List<Result<Long>> results;
    // 先に両方の行を押さえておき、2 つの停止が待っていることを確かめてから、保存する
    try (var held =
            new HeldChange(
                jdbc,
                "select staff_id from accounts.staff_member where active order by staff_id for update");
        var executor = Executors.newFixedThreadPool(2)) {
      Future<Result<Long>> first =
          executor.submit(() -> administration.deactivate("hanako@example.com"));
      Future<Result<Long>> second =
          executor.submit(() -> administration.deactivate("jiro@example.com"));
      held.awaitWaiting(2);
      held.commit();
      results = List.of(first.get(), second.get());
    }

    assertThat(results).filteredOn(result -> result instanceof Result.Ok).hasSize(1);
    assertThat(results).contains(Result.refused(RefusalReason.LAST_ACTIVE_STAFF));
    assertThat(countOf("accounts.staff_member where active")).isEqualTo(1);
  }

  @Test
  void 同時の停止を何度くり返しても_行き詰まらず_有効なスタッフは_1_人残る() throws Exception {
    for (int round = 0; round < 10; round++) {
      jdbc.update("update accounts.staff_member set active = true");
      AtomicInteger turn = new AtomicInteger();

      List<Result<Long>> results =
          Concurrently.run(
              2,
              () ->
                  administration.deactivate(
                      turn.getAndIncrement() == 0 ? "hanako@example.com" : "jiro@example.com"));

      assertThat(results).filteredOn(result -> result instanceof Result.Ok).hasSize(1);
      assertThat(countOf("accounts.staff_member where active")).isEqualTo(1);
    }
  }

  private SessionToken login(String email) {
    Credentials credentials = email.startsWith("hanako") ? hanako : jiro;
    return ((Result.Ok<LoginTicket>) accounts.loginStaff(SessionToken.NONE, credentials))
        .value()
        .token();
  }

  private boolean active(String email) {
    return jdbc.queryForObject(
        "select active from accounts.staff_member where email = ?", Boolean.class, email);
  }

  private String staffRows() {
    return String.join(
        "|",
        jdbc.queryForList(
            "select t::text from accounts.staff_member t order by staff_id", String.class));
  }
}
