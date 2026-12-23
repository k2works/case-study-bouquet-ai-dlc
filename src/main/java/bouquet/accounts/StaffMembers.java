package bouquet.accounts;

import bouquet.operationlog.NewEntry;
import bouquet.operationlog.OperationLog;
import bouquet.shared.Actor;
import bouquet.shared.Change;
import bouquet.shared.Conflict;
import bouquet.shared.FieldErrors;
import bouquet.shared.Page;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.Secret;
import bouquet.shared.database.Transactions;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

/**
 * 担当者の管理（S10、K9 の issueTemporaryPassword、BR11）。どの操作も、管理者だけが使える。
 *
 * <p>変える操作は、全体で 1 つの鍵で 1 つずつ行う。使える管理者の数を、正しく数えるためである（BR11.5）。パスワードの計算は、鍵を取る前に済ませる。
 */
@Service
public class StaffMembers {
  /** 使える管理者が、ほかにいない（BR11.5）。 */
  public static final String LAST_ADMIN = "last-admin";

  private final AccountStore store;
  private final Accounts accounts;
  private final Passwords passwords;
  private final LoginEvents events;
  private final OperationLog operationLog;
  private final Transactions transactions;
  private final Clock clock;

  StaffMembers(
      AccountStore store,
      Accounts accounts,
      Passwords passwords,
      LoginEvents events,
      OperationLog operationLog,
      Transactions transactions,
      Clock clock) {
    this.store = store;
    this.accounts = accounts;
    this.passwords = passwords;
    this.events = events;
    this.operationLog = operationLog;
    this.transactions = transactions;
    this.clock = clock;
  }

  // ---- 見る ----

  /** 停止中の人も含む、担当者 ID の順の一覧（F16）。 */
  public Result<Page<StaffRecord>> list(Actor actor, int pageNumber) {
    return accounts
        .requireAdmin(actor)
        .then(admin ->
            Result.done(
                Page.load(
                    pageNumber, store.countStaff(), offset -> store.listStaff(offset, Page.SIZE))));
  }

  /** その担当者が出ている、一覧のページの番号。 */
  public Result<Integer> pageOf(Actor actor, String staffId) {
    return accounts
        .requireAdmin(actor)
        .then(admin -> Result.done(store.positionOfStaff(staffId) / Page.SIZE + 1));
  }

  public Result<StaffRecord> find(Actor actor, String staffId) {
    return accounts.requireAdmin(actor).then(admin -> findStaff(staffId));
  }

  private Result<StaffRecord> findStaff(String staffId) {
    return store
        .findStaff(staffId)
        .map(StaffMember::toRecord)
        .map(Result::done)
        .orElseGet(() -> Result.refused(Refusal.NOT_FOUND));
  }

  /** 停止の小窓を出す前に、今なら停止できるかを確かめる。できるときは、その担当者を返す。 */
  public Result<StaffRecord> checkStoppable(Actor actor, String staffId) {
    return find(actor, staffId)
        .then(staff ->
            isLastAdmin(staff.isAdmin() && staff.isActive())
                ? Result.refused(LAST_ADMIN)
                : Result.done(staff));
  }

  // ---- 登録と変更 ----

  /** 担当者を登録し、仮のパスワードを同時に出す（F17）。 */
  public Result<TemporaryPassword> register(
      Actor actor, String staffId, String name, boolean isAdmin) {
    var errors = new FieldErrors();
    StaffRules.checkStaffId(errors, staffId);
    StaffRules.checkName(errors, name);
    if (!errors.isEmpty()) {
      return accounts.requireAdmin(actor).then(admin -> errors.toResult());
    }
    return withTemporaryPassword(
        actor,
        staffId,
        issued ->
            changeAlone(
                actor,
                staffId,
                () -> {
                  if (!store.insertStaff(
                      staffId, name, isAdmin, issued.proof(), issued.expiresAt(), now(actor))) {
                    return StaffRules.staffIdTaken();
                  }
                  record(
                      actor,
                      "staff.registered",
                      staffId,
                      "担当者を登録し、仮のパスワードを出した（管理者: " + (isAdmin ? "はい" : "いいえ") + "）");
                  return Result.done(issued.toShow());
                }));
  }

  /** 氏名と、管理者かどうかを変える（F18）。ログインは終わらせず、次の操作から効く。 */
  public Result<Change<StaffRecord>> change(
      Actor actor, String staffId, int readVersion, String name, boolean isAdmin) {
    var errors = new FieldErrors();
    StaffRules.checkName(errors, name);
    if (!errors.isEmpty()) {
      return accounts.requireAdmin(actor).then(admin -> errors.toResult());
    }
    return changeMember(
        actor,
        staffId,
        readVersion,
        before -> {
          if (before.name().equals(name) && before.isAdmin() == isAdmin) {
            return Result.done(new Change<>(before.toRecord(), false));
          }
          if (!isAdmin && isLastAdmin(before.isAdmin() && before.isActive())) {
            return Result.refused(LAST_ADMIN);
          }
          store.updateStaff(staffId, name, isAdmin, now(actor));
          record(actor, "staff.changed", staffId, changedText(before, name, isAdmin));
          return findStaff(staffId).then(after -> Result.done(new Change<>(after, true)));
        });
  }

  private static String changedText(StaffMember before, String name, boolean isAdmin) {
    var changes = new ArrayList<String>();
    if (!before.name().equals(name)) {
      changes.add("氏名を変えた");
    }
    if (before.isAdmin() != isAdmin) {
      changes.add(isAdmin ? "管理者にした" : "管理者から外した");
    }
    return "担当者を変えた（" + String.join("、", changes) + "）";
  }

  // ---- 停止と解除 ----

  /**
   * 担当者を停止する（F19）。すでに停止していれば、何も変えない。
   *
   * <p>ログインは消さない。次の操作のときに、使えない理由を本人に示して終える（BR11.4）。
   */
  public Result<Change<StaffRecord>> stop(Actor actor, String staffId, int readVersion) {
    return changeMember(
        actor,
        staffId,
        readVersion,
        before -> {
          if (!before.isActive()) {
            return Result.done(new Change<>(before.toRecord(), false));
          }
          if (isLastAdmin(before.isAdmin())) {
            return Result.refused(LAST_ADMIN);
          }
          store.setActive(staffId, false, now(actor));
          record(actor, "staff.stopped", staffId, "担当者を停止した");
          return findStaff(staffId).then(after -> Result.done(new Change<>(after, true)));
        });
  }

  /** 停止を解除し、新しい仮のパスワードを同時に出す（BR11.6）。前のパスワードとログインは使えなくなる。 */
  public Result<TemporaryPassword> resume(Actor actor, String staffId, int readVersion) {
    return withTemporaryPassword(
        actor,
        staffId,
        issued ->
            changeMember(
                actor,
                staffId,
                readVersion,
                before -> {
                  if (before.isActive()) {
                    return conflictWith(before);
                  }
                  store.setActive(staffId, true, now(actor));
                  replacePassword(actor, issued);
                  record(actor, "staff.resumed", staffId, "担当者の停止を解除し、仮のパスワードを出した");
                  return Result.done(issued.toShow());
                }));
  }

  // ---- 仮のパスワード ----

  /**
   * 使用中の担当者に、仮のパスワードを出す（F20、K9）。
   *
   * @param readVersion 画面を開いたときの版。同じ送信が 2 回届いても、先に出した値を使えるまま残すため
   */
  public Result<TemporaryPassword> issueTemporaryPassword(
      Actor actor, String staffId, int readVersion) {
    return withTemporaryPassword(
        actor,
        staffId,
        issued ->
            changeMember(
                actor,
                staffId,
                readVersion,
                before -> {
                  if (!before.isActive()) {
                    return Result.refused(Accounts.ACCOUNT_STOPPED);
                  }
                  replacePassword(actor, issued);
                  record(actor, "temporary-password.issued", staffId, "仮のパスワードを出した");
                  return Result.done(issued.toShow());
                }));
  }

  /** 作った仮のパスワードと、保存する形。 */
  private record Issued(TemporaryPassword toShow, String proof) {
    Instant expiresAt() {
      return toShow.expiresAt();
    }
  }

  /** 仮のパスワードと、保存する形を作ってから進む。時間がかかるため、鍵とつなぎを取る前に行う。 */
  private <T> Result<T> withTemporaryPassword(
      Actor actor, String staffId, Function<Issued, Result<T>> next) {
    return accounts
        .requireAdmin(actor)
        .then(admin -> {
          Secret password = passwords.createTemporary();
          var proof = passwords.runWithinLimit(() -> passwords.prove(password));
          var expiresAt = clock.instant().plus(Accounts.TEMPORARY_TIME);
          return next.apply(new Issued(new TemporaryPassword(staffId, password, expiresAt), proof));
        });
  }

  private void replacePassword(Actor actor, Issued issued) {
    var staffId = issued.toShow().staffId();
    store.replacePassword(staffId, issued.proof(), issued.expiresAt(), now(actor));
    events.ended(staffId, LoginEvents.End.REISSUED, store.deleteSessionsOf(staffId));
  }

  // ---- 共通の順番 ----

  private <T> Result<T> changeMember(
      Actor actor, String staffId, int readVersion, Function<StaffMember, Result<T>> work) {
    return changeAlone(
        actor,
        staffId,
        () -> {
          var found = store.findStaff(staffId);
          if (found.isEmpty()) {
            return Result.refused(Refusal.NOT_FOUND);
          }
          return found.get().version() == readVersion
              ? work.apply(found.get())
              : conflictWith(found.get());
        });
  }

  /**
   * 1 つのまとまりの中で、全体の鍵、操作する人と相手の行の順に押さえてから動かす（NFR7.4）。
   *
   * <p>画面を開いた後や、関門を通った後に管理者から外された人は、ここで断る（NFR3.8）。
   */
  private <T> Result<T> changeAlone(Actor actor, String staffId, Supplier<Result<T>> work) {
    return accounts
        .requireAdmin(actor)
        .then(admin ->
            transactions.runInOneTransaction(
                actor,
                () -> {
                  store.lockAdministration();
                  var isAdminNow =
                      store.lockStaff(List.of(actor.id(), staffId)).stream()
                          .anyMatch(staff ->
                              staff.staffId().equals(actor.id())
                                  && staff.isAdmin()
                                  && staff.isActive());
                  return isAdminNow ? work.get() : Result.refused(Accounts.ADMIN_ONLY);
                }));
  }

  /** ほかに使える管理者がいないか。変える操作では、全体の鍵を取った後に呼ぶ。 */
  private boolean isLastAdmin(boolean isActiveAdmin) {
    return isActiveAdmin && store.countActiveAdmins() <= 1;
  }

  private static <T> Result<T> conflictWith(StaffMember current) {
    return Result.refused(
        Refusal.CHANGED_BY_OTHER,
        new Conflict(current.updatedBy(), current.updatedAt(), current.toRecord()));
  }

  private Update now(Actor actor) {
    return Update.by(actor, clock.instant());
  }

  /** 操作の記録に残す。氏名とパスワードは渡さない（BR12.5）。 */
  private void record(Actor actor, String operationKind, String staffId, String content) {
    operationLog.appendEntry(actor, NewEntry.of(operationKind, "staff", staffId, content));
  }

  /**
   * 担当者の行に残す、最後の変更。
   *
   * @param staffId 変えた担当者。この PC の命令で変えたときは null
   */
  record Update(@Nullable String staffId, Instant time) {
    static Update by(Actor actor, Instant time) {
      return new Update(actor.isStaff() ? actor.id() : null, time);
    }
  }
}
