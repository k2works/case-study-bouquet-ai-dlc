package com.bouquet.accounts.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.parts.Operator;
import com.bouquet.shared.OperatorKind;
import com.bouquet.shared.Role;
import com.bouquet.testing.DatabaseTest;
import java.time.OffsetDateTime;
import java.util.Set;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** アカウントの 3 つのデータの、保存と読み出しを確かめます。 */
@Tag("u1")
class AccountsStoreTest extends DatabaseTest {

  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-21T10:00:00+09:00");

  @Autowired private CustomerRepository customers;
  @Autowired private StaffMemberRepository staffMembers;
  @Autowired private LoginSessionStore sessions;

  @Test
  void 得意先を保存し_メールアドレスで読み出せる() {
    Customer saved =
        customers.save(new Customer(null, "例 太郎", "taro@example.com", "000-0000-0001", "ハッシュ"));

    assertThat(saved.customerId()).isNotNull();
    assertThat(customers.findByEmail("taro@example.com")).contains(saved);
    assertThat(customers.findByEmail("jiro@example.com")).isEmpty();
  }

  @Test
  void スタッフを役割とともに保存し_メールアドレスで読み出せる() {
    StaffMember saved = saveStaff(Role.FLORIST, Role.ORDER_CLERK);

    assertThat(staffMembers.findByEmail("staff@example.com")).contains(saved);
    assertThat(saved.roleSet()).containsExactlyInAnyOrder(Role.FLORIST, Role.ORDER_CLERK);
  }

  @Test
  void ログインの状態から_得意先を求められる() {
    Customer customer =
        customers.save(new Customer(null, "例 太郎", "taro@example.com", "000-0000-0001", "ハッシュ"));
    sessions.add(
        new LoginSession("a".repeat(64), OperatorKind.CUSTOMER, customer.customerId(), NOW));

    assertThat(sessions.find("a".repeat(64)).map(LoginState::operator))
        .contains(new Operator(OperatorKind.CUSTOMER, customer.customerId(), "例 太郎", Set.of()));
  }

  @Test
  void ログインの状態から_スタッフと最新の役割を_1_回の問い合わせで求められる() {
    StaffMember staff = saveStaff(Role.FLORIST, Role.PURCHASER);
    sessions.add(new LoginSession("b".repeat(64), OperatorKind.STAFF, staff.staffId(), NOW));

    int queries =
        queryCounter.countDuring(() ->
            assertThat(sessions.find("b".repeat(64)).map(LoginState::operator))
                .contains(
                    new Operator(
                        OperatorKind.STAFF,
                        staff.staffId(),
                        "例 花子",
                        Set.of(Role.FLORIST, Role.PURCHASER))));

    assertThat(queries).isEqualTo(1);
  }

  @Test
  void 消したログインの状態と_ない番号からは_何も求められない() {
    Customer customer =
        customers.save(new Customer(null, "例 太郎", "taro@example.com", "000-0000-0001", "ハッシュ"));
    sessions.add(
        new LoginSession("c".repeat(64), OperatorKind.CUSTOMER, customer.customerId(), NOW));

    sessions.remove("c".repeat(64));
    sessions.remove("d".repeat(64));

    assertThat(sessions.find("c".repeat(64))).isEmpty();
  }

  private StaffMember saveStaff(Role... roles) {
    return staffMembers.save(
        StaffMember.withRoles("例 花子", "staff@example.com", "ハッシュ", Set.of(roles)));
  }
}
