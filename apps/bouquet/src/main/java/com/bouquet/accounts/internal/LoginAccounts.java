package com.bouquet.accounts.internal;

import com.bouquet.accounts.parts.Operator;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.OperatorKind;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

/** ログインの相手を、得意先とスタッフのどちらか一方だけから探します（BR2.4）。 */
@Component
class LoginAccounts {

  private final CustomerRepository customers;
  private final StaffMemberRepository staffMembers;

  LoginAccounts(CustomerRepository customers, StaffMemberRepository staffMembers) {
    this.customers = customers;
    this.staffMembers = staffMembers;
  }

  Optional<Account> find(OperatorKind kind, String email) {
    // 保存できない文字を含むアドレスは、誰のものでもないので、空として探します
    String searched = InputCheck.hasBrokenCharacter(email) ? "" : EmailAddress.normalize(email);
    return switch (kind) {
      case CUSTOMER -> customers.findByEmail(searched).map(LoginAccounts::accountOf);
      case STAFF -> staffMembers.findByEmail(searched).map(LoginAccounts::accountOf);
    };
  }

  static Operator operatorOf(Customer customer) {
    return new Operator(OperatorKind.CUSTOMER, customer.customerId(), customer.name(), Set.of());
  }

  private static Account accountOf(Customer customer) {
    return new Account(operatorOf(customer), customer.passwordHash(), true);
  }

  private static Account accountOf(StaffMember staff) {
    Operator operator =
        new Operator(OperatorKind.STAFF, staff.staffId(), staff.name(), staff.roleSet());
    return new Account(operator, staff.passwordHash(), staff.active());
  }

  /**
   * ログインの相手です。
   *
   * @param active スタッフが停止されていれば false。得意先はいつも true
   */
  record Account(Operator operator, String passwordHash, boolean active) {}
}
