package com.bouquet.accounts.internal;

import com.bouquet.accounts.parts.NewStaff;
import com.bouquet.accounts.parts.StaffAdministration;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.Limits;
import com.bouquet.shared.OperatorKind;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.ViolatedConstraint;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * スタッフの追加と停止です（BR31.1〜BR31.3）。
 *
 * <p>取引はここで張ります。操作ごとに 1 つの取引で、途中で例外が出れば、すべて元に戻ります（NFR8.59）。
 */
@Service
class StaffAdministrationService implements StaffAdministration {

  private static final String EMAIL = "email";
  private static final String EMAIL_CONSTRAINT = "staff_member_email_key";

  private final StaffMemberRepository staffMembers;
  private final AccountEdits edits;
  private final LoginSessionStore sessions;
  private final PasswordHasher passwordHasher;
  private final TransactionTemplate transaction;

  StaffAdministrationService(
      StaffMemberRepository staffMembers,
      AccountEdits edits,
      LoginSessionStore sessions,
      PasswordHasher passwordHasher,
      TransactionTemplate transaction) {
    this.staffMembers = staffMembers;
    this.edits = edits;
    this.sessions = sessions;
    this.passwordHasher = passwordHasher;
    this.transaction = transaction;
  }

  @Override
  public Result<Long> add(NewStaff staff) {
    char[] password = staff.password();
    try {
      return transaction
          .execute(_ -> checked(staff))
          .then(checked -> save(checked, passwordHasher.hash(new String(password))));
    } finally {
      // 保存用の値を作ったら、すぐ捨てる
      Arrays.fill(password, '\0');
    }
  }

  @Override
  public Result<Long> deactivate(String email) {
    String normalized = EmailAddress.normalize(email);
    return transaction.execute(status -> {
      Result<Long> result = deactivated(normalized);
      if (!(result instanceof Result.Ok<Long>)) {
        status.setRollbackOnly();
      }
      return result;
    });
  }

  /** 5 つの欄をすべて調べ、欄の順に、最初に当てはまった誤りだけを集めます。そろえた値を返します。 */
  private Result<Checked> checked(NewStaff staff) {
    InputCheck check = new InputCheck();
    String name = check.text("name", staff.name(), Limits.NAME_LENGTH);
    String email =
        EmailAddress.normalize(
            RegistrationSteps.checkedText(
                check, EMAIL, staff.email(), Limits.EMAIL_LENGTH, EmailAddress::hasShape));
    if (noErrorOn(check, EMAIL) && staffMembers.findByEmail(email).isPresent()) {
      check.reject(EMAIL, FieldReason.DUPLICATE);
    }
    if (staff.roles().isEmpty()) {
      check.reject("roles", FieldReason.EMPTY);
    }
    String password = new String(staff.password());
    PasswordRule.violationOf(password)
        .ifPresent(reason ->
            check.reject(
                "password",
                reason,
                reason == FieldReason.TOO_LONG
                    ? String.valueOf(InputCheck.lengthOf(password))
                    : null));
    return check.resultOf(() -> new Checked(name, email, staff));
  }

  /** 保存します。同時に同じメールアドレスが届いたときは、決まりに当たるので、重なりとして断ります（NFR8.58）。 */
  private Result<Long> save(Checked checked, String passwordHash) {
    try {
      return transaction.execute(_ -> {
        if (staffMembers.findByEmail(checked.email()).isPresent()) {
          return duplicate();
        }
        StaffMember saved =
            staffMembers.save(
                StaffMember.withRoles(
                    checked.name(), checked.email(), passwordHash, checked.source().roles()));
        return Result.ok(saved.staffId());
      });
    } catch (RuntimeException failure) {
      return ViolatedConstraint.nameIn(failure)
          .filter(EMAIL_CONSTRAINT::equals)
          .map(_ -> StaffAdministrationService.<Long>duplicate())
          .orElseThrow(() -> failure);
    }
  }

  /**
   * 有効なスタッフの行を、番号の小さい順にすべてロックしてから、人数を数えて停止します（BR31.3）。
   *
   * <p>ロックしてから数えるので、同時の 2 つの停止は、後の側が待ち、待った後の人数で判断します。
   */
  private Result<Long> deactivated(String email) {
    Optional<Long> found = edits.findStaffIdByEmail(email);
    if (found.isEmpty()) {
      return Result.refused(RefusalReason.NOT_FOUND);
    }
    long staffId = found.get();
    List<Long> active = edits.lockActiveStaff();
    if (!active.contains(staffId)) {
      // すでに停止している。最後の 1 人の検査より先に、成功にする（BR31.2）
      return Result.ok(staffId);
    }
    if (active.size() == 1) {
      return Result.refused(RefusalReason.LAST_ACTIVE_STAFF);
    }
    edits.deactivateStaff(staffId);
    sessions.removeAllOf(OperatorKind.STAFF, staffId);
    return Result.ok(staffId);
  }

  private static boolean noErrorOn(InputCheck check, String field) {
    return check.errors().stream().map(FieldError::field).noneMatch(field::equals);
  }

  private static <T> Result<T> duplicate() {
    return Result.invalid(List.of(new FieldError(EMAIL, FieldReason.DUPLICATE)));
  }

  /** 調べ終えた、追加の入力です。 */
  private record Checked(String name, String email, NewStaff source) {}
}
