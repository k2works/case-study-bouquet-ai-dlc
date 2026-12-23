package bouquet.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.shared.Actor;
import bouquet.shared.Conflict;
import bouquet.shared.FieldError;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.Secret;
import bouquet.testing.Fixtures;
import bouquet.testing.LoggedOperation;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.Together;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

@Tag("u2")
@DisplayName("担当者の管理（US2.3、US2.4、BR11、NFR3.7、NFR3.8、NFR7.3、NFR7.4、NFR8.3）")
class StaffMembersTest {
  private static final Actor SATO = Actor.staff("sato", true);
  private static final Actor TANAKA = Actor.staff("tanaka", true);
  private static final String START = "2026-04-06T00:00:00Z";
  private static final Secret OWN = new Secret("春の 花束を つくる花屋");
  private static final int TIMES = 50;

  private static JdbcClient owner;
  private static TestClock clock;
  private static TestApp app;
  private static Accounts accounts;
  private static StaffMembers members;

  @BeforeAll
  static void start() {
    var database = TestDatabase.migrated();
    owner = database.asOwner();
    clock = new TestClock(START);
    app = TestApp.withoutWeb(database.app(), clock);
    accounts = app.get(Accounts.class);
    members = app.get(StaffMembers.class);
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  /** 使える管理者は佐藤 1 人だけで、田中は管理者ではない。 */
  @BeforeEach
  void prepare() {
    clock.set(START);
    owner
        .sql("DELETE FROM login_session; DELETE FROM staff_member; DELETE FROM operation_entry")
        .update();
    Fixtures.staff(owner, "sato", "佐藤", true);
    Fixtures.staff(owner, "tanaka", "田中", false);
  }

  // ---- 管理者だけ ----

  @Test
  @DisplayName("どの操作も、管理者でない人と、画面を開いた後に外されたか停止された人を断る")
  void refusesOthers() {
    var operations =
        Stream.<Function<Actor, Result<?>>>of(
            actor -> members.register(actor, "new", "新人", false),
            actor -> members.change(actor, "sato", 1, "変えた", true),
            actor -> members.stop(actor, "sato", 1),
            actor -> members.resume(actor, "sato", 1),
            actor -> members.issueTemporaryPassword(actor, "sato", 1));
    var reads =
        Stream.<Function<Actor, Result<?>>>of(
            actor -> members.list(actor, 1),
            actor -> members.find(actor, "sato"),
            actor -> members.checkStoppable(actor, "sato"));

    reads.forEach(read ->
        assertThat(reasonOf(read.apply(Actor.staff("tanaka", false)))).isEqualTo("admin-only"));
    operations.forEach(operation -> {
      assertThat(reasonOf(operation.apply(Actor.staff("tanaka", false)))).isEqualTo("admin-only");
      // 関門を通った後に外された人は、管理者のつもりで呼んでも断る。
      assertThat(reasonOf(operation.apply(TANAKA))).isEqualTo("admin-only");
      owner
          .sql(
              "UPDATE staff_member SET is_admin = true, is_active = false"
                  + " WHERE staff_id = 'tanaka'")
          .update();
      assertThat(reasonOf(operation.apply(TANAKA))).isEqualTo("admin-only");
      owner
          .sql(
              "UPDATE staff_member SET is_admin = false, is_active = true"
                  + " WHERE staff_id = 'tanaka'")
          .update();
    });
    assertThat(stateOf("sato")).isEqualTo("管理者 使用中 1");
    assertThat(LoggedOperation.readAll(owner)).isEmpty();
  }

  // ---- 一覧と登録 ----

  @Test
  @DisplayName("停止中の人も含めて、担当者 ID の順に 50 件ずつ示す")
  void listsEveryone() {
    for (var i = 0; i < 50; i++) {
      Fixtures.staff(owner, "a%02d".formatted(i), "担当 " + i, false);
    }
    owner.sql("UPDATE staff_member SET is_active = false WHERE staff_id = 'tanaka'").update();

    var first = members.list(SATO, 1).value();
    var second = members.list(SATO, 2).value();

    assertThat(first.items()).hasSize(50).first().extracting(StaffRecord::staffId).isEqualTo("a00");
    assertThat(second.items()).extracting(StaffRecord::staffId).containsExactly("sato", "tanaka");
    assertThat(second.items().getLast().isActive()).isFalse();
    assertThat(members.find(SATO, "tanaka").value()).isEqualTo(second.items().getLast());
    assertThat(reasonOf(members.find(SATO, "dare"))).isEqualTo(Refusal.NOT_FOUND);
  }

  @Test
  @DisplayName("登録すると、24 時間使える仮のパスワードでログインでき、氏名とパスワードは記録に残らない")
  void registers() {
    var issued = members.register(SATO, "suzuki", "鈴木 次郎", true).value();

    assertThat(issued.expiresAt()).isEqualTo(Instant.parse("2026-04-07T00:00:00Z"));
    assertThat(accounts.logIn("suzuki", issued.password()).value().mustChangePassword()).isTrue();
    var saved = members.find(SATO, "suzuki").value();
    assertThat(saved.updatedBy()).isEqualTo("sato");
    assertThat(saved.updatedAt()).isEqualTo(Instant.parse(START));
    assertThat(stateOf("suzuki")).isEqualTo("管理者 使用中 1");
    assertThat(LoggedOperation.readAll(owner))
        .containsExactly(
            new LoggedOperation(
                "staff", "sato", "staff.registered", "suzuki", "担当者を登録し、仮のパスワードを出した（管理者: はい）"));
  }

  @Test
  @DisplayName("停止中の人も含めて、同じ担当者 ID では登録できない。誤りはまとめて返す")
  void checksRegistration() {
    owner.sql("UPDATE staff_member SET is_active = false WHERE staff_id = 'tanaka'").update();

    assertThat(members.register(SATO, "tanaka", "別の田中", false).refusal().fieldErrors())
        .containsExactly(new FieldError("staffId", "この担当者IDは使われています。"));
    assertThat(members.register(SATO, "田中", "", false).refusal().fieldErrors())
        .containsExactly(
            new FieldError("staffId", "半角の英字、数字、ハイフンで、20文字までで入れてください。"),
            new FieldError("name", "氏名を入れてください。"));
    assertThat(members.register(SATO, "a", "あ".repeat(51), false).refusal().fieldErrors())
        .containsExactly(new FieldError("name", "50文字までで入れてください。"));
  }

  @Test
  @DisplayName("同じ登録が同時に 2 回届いても、1 人だけができ、返した仮のパスワードを使える")
  void registersOnce() {
    var results = Together.run(2, i -> members.register(SATO, "suzuki", "鈴木", false));

    var done = results.stream().map(result -> (Result<?>) result).filter(Result::isDone).toList();
    assertThat(done).hasSize(1);
    var issued = (TemporaryPassword) done.getFirst().value();
    assertThat(accounts.logIn("suzuki", issued.password()).isDone()).isTrue();
  }

  // ---- 変更 ----

  @Test
  @DisplayName("管理者にするか外すと、ログインを終えずに、その人の次の操作から効く")
  void changesAdmin() {
    var token = logIn("tanaka");

    var changed = members.change(SATO, "tanaka", versionOf("tanaka"), "田中 一郎", true).value();

    assertThat(changed.isChanged()).isTrue();
    assertThat(accounts.identifyStaff(token).value().actor().isAdmin()).isTrue();
    assertThat(lastOperation().operationKind()).isEqualTo("staff.changed");
    assertThat(lastOperation().content()).isEqualTo("担当者を変えた（氏名を変えた、管理者にした）");

    members.change(TANAKA, "sato", 1, "佐藤", false).value();
    assertThat(lastOperation().content()).isEqualTo("担当者を変えた（管理者から外した）");
    assertThat(reasonOf(members.list(Actor.staff("sato", false), 1))).isEqualTo("admin-only");
  }

  @Test
  @DisplayName("先に変えられていたら、今の値を返して断る。命令が変えたときは、変えた人がない。同じ値なら何もしない")
  void checksVersion() {
    members.change(SATO, "tanaka", 1, "田中 一郎", true).value();
    var conflict = (Conflict) members.change(SATO, "tanaka", 1, "別", false).refusal().details();
    assertThat(conflict.changedBy()).isEqualTo("sato");
    assertThat(conflict.currentValue()).isEqualTo(members.find(SATO, "tanaka").value());

    accounts.reissueAdminPassword(Actor.system("reset-admin-password"), "tanaka").value();
    var byCommand = (Conflict) members.stop(SATO, "tanaka", 2).refusal().details();
    assertThat(byCommand.changedBy()).isNull();
    assertThat(byCommand.changedAt()).isEqualTo(Instant.parse(START));
    assertThat(reasonOf(members.issueTemporaryPassword(SATO, "tanaka", 2)))
        .isEqualTo(Refusal.CHANGED_BY_OTHER);

    var same = members.change(SATO, "tanaka", 3, "田中 一郎", true).value();
    assertThat(same.isChanged()).isFalse();
    assertThat(versionOf("tanaka")).isEqualTo(3);
  }

  // ---- 停止と解除 ----

  @Test
  @DisplayName("停止した人は、次の操作で、使えない理由とともに断られる")
  void stopsMember() {
    var token = logIn("tanaka");

    members.stop(SATO, "tanaka", versionOf("tanaka")).value();

    assertThat(reasonOf(accounts.identifyStaff(token))).isEqualTo(Accounts.ACCOUNT_STOPPED);
    assertThat(reasonOf(accounts.identifyStaff(token))).isEqualTo(Accounts.NOT_LOGGED_IN);
    assertThat(reasonOf(accounts.logIn("tanaka", OWN))).isEqualTo(Accounts.ACCOUNT_STOPPED);
    assertThat(lastOperation())
        .isEqualTo(new LoggedOperation("staff", "sato", "staff.stopped", "tanaka", "担当者を停止した"));
  }

  @Test
  @DisplayName("最後の使える管理者は、停止も、管理者から外すこともできない。ほかにいれば、自分でもできる")
  void keepsLastAdmin() {
    Fixtures.staff(owner, "stopped", "停止中", true);
    owner.sql("UPDATE staff_member SET is_active = false WHERE staff_id = 'stopped'").update();

    assertThat(reasonOf(members.checkStoppable(SATO, "sato"))).isEqualTo(StaffMembers.LAST_ADMIN);
    assertThat(reasonOf(members.stop(SATO, "sato", 1))).isEqualTo(StaffMembers.LAST_ADMIN);
    assertThat(reasonOf(members.change(SATO, "sato", 1, "佐藤", false)))
        .isEqualTo(StaffMembers.LAST_ADMIN);
    assertThat(members.change(SATO, "sato", 1, "佐藤 花子", true).isDone()).isTrue();
    assertThat(members.checkStoppable(SATO, "tanaka").isDone()).isTrue();

    members.change(SATO, "tanaka", 1, "田中", true).value();
    assertThat(members.stop(SATO, "sato", 2).isDone()).isTrue();
  }

  @Test
  @DisplayName("停止を解除すると、新しい仮のパスワードだけが使え、残っていたログインは終わり、管理者のまま戻る")
  void resumesMember() {
    members.change(SATO, "tanaka", 1, "田中", true).value();
    var token = logIn("tanaka");
    var version = versionOf("tanaka");
    members.stop(SATO, "tanaka", version).value();

    var issued = members.resume(SATO, "tanaka", version + 1).value();

    assertThat(reasonOf(accounts.identifyStaff(token))).isEqualTo(Accounts.NOT_LOGGED_IN);
    assertThat(reasonOf(accounts.logIn("tanaka", OWN))).isEqualTo(Accounts.LOGIN_FAILED);
    assertThat(accounts.logIn("tanaka", issued.password()).value().mustChangePassword()).isTrue();
    assertThat(stateOf("tanaka")).startsWith("管理者 使用中");
    assertThat(lastOperation())
        .isEqualTo(
            new LoggedOperation(
                "staff", "sato", "staff.resumed", "tanaka", "担当者の停止を解除し、仮のパスワードを出した"));
    assertThat(reasonOf(members.resume(SATO, "tanaka", versionOf("tanaka"))))
        .isEqualTo(Refusal.CHANGED_BY_OTHER);
  }

  // ---- 仮のパスワード ----

  @Test
  @DisplayName("仮のパスワードを出すと、前のパスワードとログインは使えず、失敗による停止も解ける。24 時間で切れる")
  void issuesTemporaryPassword() {
    var token = logIn("tanaka");
    for (var i = 0; i < 5; i++) {
      accounts.logIn("tanaka", new Secret("chigau-password"));
    }
    var version = versionOf("tanaka");

    var issued = members.issueTemporaryPassword(SATO, "tanaka", version).value();

    assertThat(reasonOf(accounts.identifyStaff(token))).isEqualTo(Accounts.NOT_LOGGED_IN);
    assertThat(accounts.logIn("tanaka", issued.password()).isDone()).isTrue();
    assertThat(lastOperation())
        .isEqualTo(
            new LoggedOperation(
                "staff", "sato", "temporary-password.issued", "tanaka", "仮のパスワードを出した"));
    clock.advance(Duration.ofHours(24));
    assertThat(reasonOf(accounts.logIn("tanaka", issued.password())))
        .isEqualTo(Accounts.TEMPORARY_EXPIRED);
  }

  @Test
  @DisplayName("同じ送信が 2 回届いても 2 つ目は断られ、先に出した仮のパスワードを使える")
  void issuesOnce() {
    var results = Together.run(2, i -> members.issueTemporaryPassword(SATO, "tanaka", 1));

    var done = results.stream().map(result -> (Result<?>) result).filter(Result::isDone).toList();
    assertThat(done).hasSize(1);
    var issued = (TemporaryPassword) done.getFirst().value();
    assertThat(accounts.logIn("tanaka", issued.password()).isDone()).isTrue();
    assertThat(LoggedOperation.readAll(owner)).hasSize(1);
  }

  @Test
  @DisplayName("停止中の人には出さない。自分には出せ、自分のログインも終わる")
  void issuesForActiveMembers() {
    members.stop(SATO, "tanaka", 1).value();
    assertThat(reasonOf(members.issueTemporaryPassword(SATO, "tanaka", 2)))
        .isEqualTo(Accounts.ACCOUNT_STOPPED);

    var token = logIn("sato");
    members.issueTemporaryPassword(SATO, "sato", versionOf("sato")).value();
    assertThat(reasonOf(accounts.identifyStaff(token))).isEqualTo(Accounts.NOT_LOGGED_IN);
  }

  @Test
  @DisplayName("版は、自分でパスワードを決めると進み、ログインの成否では進まない")
  void countsVersion() {
    logIn("tanaka");
    var decided = members.find(SATO, "tanaka").value();
    accounts.logIn("tanaka", new Secret("chigau-password"));
    accounts.logIn("tanaka", OWN).value();

    assertThat(decided.version()).isEqualTo(2);
    assertThat(decided.updatedBy()).isEqualTo("tanaka");
    assertThat(members.find(SATO, "tanaka").value()).isEqualTo(decided);
    // 決める前に開いた画面からは、本人のパスワードを置き換えない。
    assertThat(reasonOf(members.issueTemporaryPassword(SATO, "tanaka", 1)))
        .isEqualTo(Refusal.CHANGED_BY_OTHER);
  }

  // ---- 途中の失敗と、同時の操作 ----

  @Test
  @DisplayName("記録を残せなければ、登録、変更、停止、解除、仮のパスワードの置き換えのどれも行わない")
  void changesNothingWithoutEntry() {
    var token = logIn("tanaka");
    var version = versionOf("tanaka");
    members.register(SATO, "stopped", "停止中", false).value();
    members.stop(SATO, "stopped", 1).value();
    var before = members.list(SATO, 1).value();
    owner.sql("REVOKE INSERT ON operation_entry FROM bouquet_app").update();
    try {
      assertThatThrownBy(() -> members.change(SATO, "tanaka", version, "別の名前", true))
          .isInstanceOf(DataAccessException.class);
      assertThatThrownBy(() -> members.resume(SATO, "stopped", 2))
          .isInstanceOf(DataAccessException.class);
      assertThatThrownBy(() -> members.issueTemporaryPassword(SATO, "tanaka", version))
          .isInstanceOf(DataAccessException.class);
      assertThatThrownBy(() -> members.stop(SATO, "tanaka", version))
          .isInstanceOf(DataAccessException.class);
      assertThatThrownBy(() -> members.register(SATO, "suzuki", "鈴木", false))
          .isInstanceOf(DataAccessException.class);
    } finally {
      owner.sql("GRANT INSERT ON operation_entry TO bouquet_app").update();
    }

    assertThat(accounts.identifyStaff(token).isDone()).isTrue();
    assertThat(accounts.logIn("tanaka", OWN).isDone()).isTrue();
    assertThat(reasonOf(members.find(SATO, "suzuki"))).isEqualTo(Refusal.NOT_FOUND);
    assertThat(members.list(SATO, 1).value()).isEqualTo(before);
  }

  @ParameterizedTest
  @ValueSource(strings = {"停止と停止", "外すと外す", "停止と外す"})
  @DisplayName("2 人の管理者がお互いを同時に停止するか外しても、50 回とも 1 人が残る")
  void keepsOneAdminTogether(String operations) {
    for (var i = 0; i < TIMES; i++) {
      owner.sql("UPDATE staff_member SET is_active = true, is_admin = true, version = 1").update();

      var results =
          Together.run(
              2,
              n -> {
                var actor = n == 0 ? SATO : TANAKA;
                var target = n == 0 ? "tanaka" : "sato";
                var stops = operations.equals("停止と停止") || (operations.equals("停止と外す") && n == 0);
                return stops
                    ? members.stop(actor, target, 1).isDone()
                    : members.change(actor, target, 1, n == 0 ? "田中" : "佐藤", false).isDone();
              });

      assertThat(results).containsExactlyInAnyOrder(true, false);
      assertThat(
              owner
                  .sql("SELECT count(*) FROM staff_member WHERE is_admin AND is_active")
                  .query(Integer.class)
                  .single())
          .isEqualTo(1);
    }
  }

  // ---- 道具 ----

  /** 自分のパスワードを決めてある担当者として、ログインする。 */
  private static Secret logIn(String staffId) {
    return accounts.changePassword(Actor.staff(staffId, false), OWN).value();
  }

  private static int versionOf(String staffId) {
    return members.find(SATO, staffId).value().version();
  }

  private static String stateOf(String staffId) {
    return owner
        .sql("SELECT is_admin, is_active, version FROM staff_member WHERE staff_id = :id")
        .param("id", staffId)
        .query((row, number) ->
            "%s %s %d"
                .formatted(
                    row.getBoolean(1) ? "管理者" : "担当者",
                    row.getBoolean(2) ? "使用中" : "停止中",
                    row.getInt(3)))
        .single();
  }

  private static LoggedOperation lastOperation() {
    List<LoggedOperation> operations = LoggedOperation.readAll(owner);
    return operations.getLast();
  }

  private static String reasonOf(Result<?> result) {
    return result.isDone() ? "断られていない" : result.refusal().reason();
  }
}
