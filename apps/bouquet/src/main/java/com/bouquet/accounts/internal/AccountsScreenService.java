package com.bouquet.accounts.internal;

import com.bouquet.accounts.parts.Operator;
import com.bouquet.accounts.screen.AccountsScreen;
import com.bouquet.accounts.screen.Credentials;
import com.bouquet.accounts.screen.CustomerRegistration;
import com.bouquet.accounts.screen.LoginTicket;
import com.bouquet.accounts.screen.OperatorView;
import com.bouquet.shared.Entrance;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.JapanClock;
import com.bouquet.shared.Limits;
import com.bouquet.shared.OperatorKind;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;
import org.springframework.stereotype.Service;

/** 会員登録とログインの決まりです（BR2.1〜BR2.5）。 */
@Service
class AccountsScreenService implements AccountsScreen {

  private static final String EMAIL = "email";
  private static final String EMAIL_CONSTRAINT = "customer_email_key";

  private final Entrance entrance;
  private final CustomerRepository customers;
  private final StaffMemberRepository staffMembers;
  private final LoginSessionStore sessions;
  private final PasswordHasher passwordHasher;
  private final SessionTokens sessionTokens;
  private final JapanClock clock;

  AccountsScreenService(
      Entrance entrance,
      CustomerRepository customers,
      StaffMemberRepository staffMembers,
      LoginSessionStore sessions,
      PasswordHasher passwordHasher,
      SessionTokens sessionTokens,
      JapanClock clock) {
    this.entrance = entrance;
    this.customers = customers;
    this.staffMembers = staffMembers;
    this.sessions = sessions;
    this.passwordHasher = passwordHasher;
    this.sessionTokens = sessionTokens;
    this.clock = clock;
  }

  @Override
  public Result<LoginTicket> registerCustomer(
      SessionToken current, CustomerRegistration registration) {
    return entrance.run(
        "accounts.registerCustomer",
        () ->
            checkedCustomer(registration)
                .map(customers::save)
                .map(customer -> openSession(current, operatorOf(customer))),
        AccountsScreenService::refusalOfSameEmail);
  }

  @Override
  public Result<LoginTicket> loginCustomer(SessionToken current, Credentials credentials) {
    return entrance.run(
        "accounts.loginCustomer",
        () -> {
          Optional<Customer> customer =
              customers.findByEmail(EmailAddress.normalize(searchable(credentials.email())));
          return matches(credentials.password(), customer.map(Customer::passwordHash))
              ? Result.ok(openSession(current, operatorOf(customer.orElseThrow())))
              : Result.refused(RefusalReason.CREDENTIALS_MISMATCH);
        });
  }

  @Override
  public Result<LoginTicket> loginStaff(SessionToken current, Credentials credentials) {
    return entrance.run(
        "accounts.loginStaff",
        () -> {
          Optional<StaffMember> staff =
              staffMembers.findByEmail(EmailAddress.normalize(searchable(credentials.email())));
          return matches(credentials.password(), staff.map(StaffMember::passwordHash))
              ? Result.ok(openSession(current, operatorOf(staff.orElseThrow())))
              : Result.refused(RefusalReason.CREDENTIALS_MISMATCH);
        });
  }

  @Override
  public Result<OperatorView> currentOperator(SessionToken token) {
    return entrance.run(
        "accounts.currentOperator",
        () ->
            Optional.of(token)
                .filter(SessionToken::isPresent)
                .flatMap(present -> sessions.findOperator(SessionTokens.idOf(present)))
                .map(operator -> Result.ok(viewOf(operator)))
                .orElseGet(() -> Result.refused(RefusalReason.NOT_LOGGED_IN)));
  }

  private Result<Customer> checkedCustomer(CustomerRegistration registration) {
    InputCheck check = new InputCheck();
    String name = check.text("name", registration.name(), Limits.NAME_LENGTH);
    String email = checkedEmail(check, registration.email());
    String phone = check.text("phone", registration.phone(), Limits.PHONE_LENGTH);
    PasswordRule.violationOf(registration.password())
        .ifPresent(reason -> check.reject("password", reason));
    return check.resultOf(
        () -> new Customer(null, name, email, phone, passwordHasher.hash(registration.password())));
  }

  private String checkedEmail(InputCheck check, String value) {
    int errorsBefore = check.errors().size();
    String email = EmailAddress.normalize(check.text(EMAIL, value, Limits.EMAIL_LENGTH));
    if (check.errors().size() > errorsBefore) {
      return email;
    }
    if (!EmailAddress.hasShape(email)) {
      check.reject(EMAIL, FieldReason.FORMAT);
    } else if (customers.findByEmail(email).isPresent()) {
      check.reject(EMAIL, FieldReason.DUPLICATE);
    }
    return email;
  }

  private boolean matches(String password, Optional<String> passwordHash) {
    String entered = password == null ? "" : password;
    return passwordHash
        .map(hash -> passwordHasher.matches(entered, hash))
        .orElseGet(() -> passwordHasher.matchesNobody(entered));
  }

  /** 保存できない文字を含むメールアドレスは、誰のものでもないので、空として探します。 */
  private static String searchable(String email) {
    return email == null || InputCheck.hasBrokenCharacter(email) ? "" : email;
  }

  /** 前のログインを消し、新しい番号のログインに替えます（BR2.5）。 */
  private LoginTicket openSession(SessionToken previous, Operator operator) {
    if (previous.isPresent()) {
      sessions.remove(SessionTokens.idOf(previous));
    }
    SessionToken token = sessionTokens.issue();
    sessions.add(
        new LoginSession(SessionTokens.idOf(token), operator.kind(), operator.id(), clock.now()));
    return new LoginTicket(token, viewOf(operator));
  }

  /** 同時に届いた会員登録が、表の決まりに当たったときだけ、故障でなく重なりとして断ります（BR2.2）。 */
  private static Optional<Result<LoginTicket>> refusalOfSameEmail(RuntimeException failure) {
    return EMAIL_CONSTRAINT.equals(violatedConstraintOf(failure))
        ? Optional.of(Result.invalid(List.of(new FieldError(EMAIL, FieldReason.DUPLICATE))))
        : Optional.empty();
  }

  private static String violatedConstraintOf(Throwable failure) {
    for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof PSQLException postgres) {
        ServerErrorMessage message = postgres.getServerErrorMessage();
        return message == null ? null : message.getConstraint();
      }
    }
    return null;
  }

  private static Operator operatorOf(Customer customer) {
    return new Operator(OperatorKind.CUSTOMER, customer.customerId(), customer.name(), Set.of());
  }

  private static Operator operatorOf(StaffMember staff) {
    return new Operator(OperatorKind.STAFF, staff.staffId(), staff.name(), staff.roleSet());
  }

  private static OperatorView viewOf(Operator operator) {
    return new OperatorView(operator.kind(), operator.name(), operator.roles());
  }
}
