package com.bouquet.accounts.internal;

import com.bouquet.accounts.screen.CustomerRegistration;
import com.bouquet.accounts.screen.LoginTicket;
import com.bouquet.shared.EntranceSteps;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.Limits;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;
import org.springframework.stereotype.Component;

/** 会員登録を、検査、パスワードの計算、保存の段に分けて行います（BR8.1、BR8.2、NFR8.10）。 */
@Component
class RegistrationSteps {

  private static final String EMAIL = "email";
  private static final String PASSWORD = "password";
  private static final String EMAIL_CONSTRAINT = "customer_email_key";

  private final CustomerRepository customers;
  private final PasswordHasher passwordHasher;
  private final HashingSlots slots;
  private final StepLimits limits;
  private final LoginOpener opener;
  private final OldRecordCleaner cleaner;

  RegistrationSteps(
      CustomerRepository customers,
      PasswordHasher passwordHasher,
      HashingSlots slots,
      StepLimits limits,
      LoginOpener opener,
      OldRecordCleaner cleaner) {
    this.customers = customers;
    this.passwordHasher = passwordHasher;
    this.slots = slots;
    this.limits = limits;
    this.opener = opener;
    this.cleaner = cleaner;
  }

  Result<LoginTicket> register(
      EntranceSteps steps, SessionToken current, CustomerRegistration registration) {
    StepLimits.Watch watch = limits.start();
    return steps
        .save(() -> checked(registration))
        .map(checked -> {
          String hash = slots.inSlot(() -> passwordHasher.hash(checked.password()));
          watch.requireTimeToSave();
          LoginTicket ticket = steps.save(() -> saveAndOpen(current, checked, hash));
          cleaner.clean(steps, watch);
          return ticket;
        });
  }

  /** 同時に届いた会員登録が、表の決まりに当たったときだけ、故障でなく登録済みとして断ります（BR2.2）。 */
  static Optional<Result<LoginTicket>> refusalOfSameEmail(RuntimeException failure) {
    return EMAIL_CONSTRAINT.equals(violatedConstraintOf(failure))
        ? Optional.of(Result.invalid(List.of(new FieldError(EMAIL, FieldReason.DUPLICATE))))
        : Optional.empty();
  }

  /** 4 つの欄をすべて調べ、欄ごとに、最初に当てはまった誤りだけを集めます。そろえた値を返します。 */
  private Result<CustomerRegistration> checked(CustomerRegistration registration) {
    limits.limitThisSave();
    InputCheck check = new InputCheck();
    String name = checkedText(check, "name", registration.name(), Limits.NAME_LENGTH);
    String email =
        EmailAddress.normalize(
            checkedText(
                check, EMAIL, registration.email(), Limits.EMAIL_LENGTH, EmailAddress::hasShape));
    if (hasNoError(check, EMAIL) && customers.findByEmail(email).isPresent()) {
      check.reject(EMAIL, FieldReason.DUPLICATE);
    }
    String phone = checkedText(check, "phone", registration.phone(), Limits.PHONE_LENGTH);
    checkPassword(check, registration.password());
    return check.resultOf(
        () -> new CustomerRegistration(name, email, phone, registration.password()));
  }

  private static String checkedText(InputCheck check, String field, String value, int maxLength) {
    return checkedText(
        check, field, value, maxLength, text -> !InputCheck.hasBrokenCharacter(text));
  }

  private static String checkedText(
      InputCheck check, String field, String value, int maxLength, Predicate<String> hasShape) {
    String text = InputCheck.strip(value);
    int length = InputCheck.lengthOf(text);
    if (text.isEmpty()) {
      check.reject(field, FieldReason.EMPTY);
    } else if (length > maxLength) {
      check.reject(field, FieldReason.TOO_LONG, String.valueOf(length));
    } else if (!hasShape.test(text)) {
      check.reject(field, FieldReason.FORMAT);
    }
    return text;
  }

  private static void checkPassword(InputCheck check, String password) {
    PasswordRule.violationOf(password)
        .ifPresent(reason ->
            check.reject(
                PASSWORD,
                reason,
                reason == FieldReason.TOO_LONG
                    ? String.valueOf(InputCheck.lengthOf(password))
                    : null));
  }

  private static boolean hasNoError(InputCheck check, String field) {
    return check.errors().stream().noneMatch(error -> error.field().equals(field));
  }

  private LoginTicket saveAndOpen(
      SessionToken current, CustomerRegistration checked, String passwordHash) {
    limits.limitThisSave();
    Customer customer =
        customers.save(
            new Customer(null, checked.name(), checked.email(), checked.phone(), passwordHash));
    return opener.open(current, LoginAccounts.operatorOf(customer), customer.email());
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
}
