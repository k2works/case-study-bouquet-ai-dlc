package com.bouquet.accounts;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.parts.CustomerContact;
import com.bouquet.accounts.parts.CustomerContacts;
import com.bouquet.accounts.parts.Operator;
import com.bouquet.accounts.parts.OperatorCheck;
import com.bouquet.accounts.parts.Requirement;
import com.bouquet.shared.OperatorKind;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestAccounts;
import java.util.Set;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 部品用の入口（契約 C1）の、断る理由の順番と、返す内容を確かめます（BR5.1、WF9）。 */
@Tag("u1")
class OperatorCheckTest extends DatabaseTest {

  @Autowired private OperatorCheck check;
  @Autowired private CustomerContacts contacts;
  @Autowired private TestAccounts testAccounts;

  @Test
  void 番号がないか_合うログインがなければ_ログインしていないとして断る() {
    for (SessionToken token : new SessionToken[] {SessionToken.NONE, new SessionToken("でたらめ")}) {
      assertThat(check.check(token, Requirement.customer()))
          .isEqualTo(Result.refused(RefusalReason.NOT_LOGGED_IN));
      assertThat(check.check(token, Requirement.staff(Role.FLORIST)))
          .isEqualTo(Result.refused(RefusalReason.NOT_LOGGED_IN));
    }
  }

  @Test
  void 得意先は_得意先向けの入口を通り_スタッフ向けの入口で断られる() {
    SessionToken token = testAccounts.loggedInCustomer();

    assertThat(check.check(token, Requirement.customer()))
        .isEqualTo(Result.ok(new Operator(OperatorKind.CUSTOMER, 1, "例 太郎", Set.of())));
    assertThat(check.check(token, Requirement.staff(Role.FLORIST)))
        .isEqualTo(Result.refused(RefusalReason.STAFF_ONLY));
  }

  @Test
  void スタッフは_役割が_1_つでも合えば通り_得意先向けの入口で断られる() {
    SessionToken token = testAccounts.loggedInStaff(Role.FLORIST, Role.PURCHASER);

    assertThat(check.check(token, Requirement.staff(Role.ORDER_CLERK, Role.PURCHASER)))
        .isInstanceOf(Result.Ok.class);
    assertThat(check.check(token, Requirement.customer()))
        .isEqualTo(Result.refused(RefusalReason.CUSTOMER_ONLY));
    assertThat(check.check(token, Requirement.staff(Role.ORDER_CLERK)))
        .isEqualTo(Result.refused(RefusalReason.ROLE_MISSING));
  }

  @Test
  void 使える人が書かれていない入口は_誰でも断られる() {
    assertThat(check.check(testAccounts.loggedInStaff(Role.values()), null))
        .isEqualTo(Result.refused(RefusalReason.ROLE_MISSING));
    assertThat(check.check(testAccounts.loggedInStaff(Role.FLORIST), Requirement.staff()))
        .isEqualTo(Result.refused(RefusalReason.ROLE_MISSING));
    assertThat(check.check(testAccounts.loggedInCustomer(), null))
        .isEqualTo(Result.refused(RefusalReason.ROLE_MISSING));
  }

  @Test
  void 役割は_確かめるたびに最新のものを読む() {
    SessionToken token = testAccounts.loggedInStaff(Role.FLORIST);

    jdbc.update("update accounts.staff_role set role = 'PURCHASER'");

    assertThat(check.check(token, Requirement.staff(Role.FLORIST)))
        .isEqualTo(Result.refused(RefusalReason.ROLE_MISSING));
  }

  @Test
  void 注文する本人の連絡先を読める() {
    Operator operator =
        ((Result.Ok<Operator>) check.check(testAccounts.loggedInCustomer(), Requirement.customer()))
            .value();

    assertThat(contacts.contactOf(operator))
        .isEqualTo(Result.ok(new CustomerContact("例 太郎", "000-0000-0001")));
  }

  @Test
  void いない得意先と_スタッフの連絡先は_読めない() {
    assertThat(contacts.contactOf(new Operator(OperatorKind.CUSTOMER, 999, "例", Set.of())))
        .isEqualTo(Result.refused(RefusalReason.NOT_FOUND));

    testAccounts.loggedInCustomer();
    assertThat(contacts.contactOf(new Operator(OperatorKind.STAFF, 1, "例", Set.of())))
        .isEqualTo(Result.refused(RefusalReason.NOT_FOUND));
  }
}
