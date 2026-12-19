package com.bouquet.accounts.internal;

import com.bouquet.accounts.parts.CustomerContact;
import com.bouquet.accounts.parts.CustomerContacts;
import com.bouquet.accounts.parts.Operator;
import com.bouquet.accounts.parts.OperatorCheck;
import com.bouquet.accounts.parts.Requirement;
import com.bouquet.shared.OperatorKind;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import java.util.Collections;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** ほかの業務の部品に、操作者の確認と連絡先を渡します（契約 C1）。 */
@Service
class AccountsPartsService implements OperatorCheck, CustomerContacts {

  private final SessionGuard guard;
  private final CustomerRepository customers;

  AccountsPartsService(SessionGuard guard, CustomerRepository customers) {
    this.guard = guard;
    this.customers = customers;
  }

  @Override
  public Result<Operator> check(SessionToken token, Requirement requirement) {
    return guard
        .use(token)
        .map(LoginState::operator)
        .then(operator ->
            refusalOf(operator, requirement)
                .<Result<Operator>>map(Result::refused)
                .orElseGet(() -> Result.ok(operator)));
  }

  @Override
  public Result<CustomerContact> contactOf(Operator operator) {
    return Optional.of(operator)
        .filter(asked -> asked.kind() == OperatorKind.CUSTOMER)
        .flatMap(customer -> customers.findById(customer.id()))
        .map(customer -> Result.ok(new CustomerContact(customer.name(), customer.phone())))
        .orElseGet(() -> Result.refused(RefusalReason.NOT_FOUND));
  }

  /** 使える人が書かれていない入口は、誰であっても断ります（BR5.1）。 */
  private static Optional<RefusalReason> refusalOf(Operator operator, Requirement requirement) {
    if (requirement == null) {
      return Optional.of(RefusalReason.ROLE_MISSING);
    }
    if (operator.kind() != requirement.kind()) {
      return Optional.of(
          requirement.kind() == OperatorKind.STAFF
              ? RefusalReason.STAFF_ONLY
              : RefusalReason.CUSTOMER_ONLY);
    }
    boolean allowed =
        requirement.kind() == OperatorKind.CUSTOMER
            || !Collections.disjoint(operator.roles(), requirement.roles());
    return allowed ? Optional.empty() : Optional.of(RefusalReason.ROLE_MISSING);
  }
}
