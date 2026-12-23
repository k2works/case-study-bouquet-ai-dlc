package bouquet.staffweb;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.accounts.StaffMembers;
import bouquet.operationlog.NewEntry;
import bouquet.operationlog.OperationLog;
import bouquet.shared.Actor;
import bouquet.shared.Result;
import bouquet.shared.database.Transactions;
import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.WebClient;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@Tag("u2")
@DisplayName("操作の記録の入口（US9.1、BR12、NFR15.3）")
class OperationLogEntryTest {
  private static final String NOW = "2026-04-06T00:20:00Z";
  private static final Actor TANAKA = Actor.staff("tanaka", false);
  private static final Pattern CONTENT =
      Pattern.compile("data-label=\"内容\">\\s*<span[^>]*>([^<]*)<");

  private static JdbcClient owner;
  private static TestClock clock;
  private static TestApp app;

  private WebClient browser;

  @BeforeAll
  static void start() {
    var database = TestDatabase.migrated();
    owner = database.asOwner();
    clock = new TestClock(NOW);
    // 確認用の日付を指定しても、操作の記録は本当の日付で探す（BR12.3）。
    app = TestApp.web(database.app(), clock, "bouquet.business-date=2020-01-01");
    Staff.createSatoWithPassword(app);
    Staff.createWithPassword(app, "tanaka", "田中", false);
    var members = app.get(StaffMembers.class);
    var admin = Actor.staff(Staff.SATO, true);
    members.register(admin, "ueda", "上田", false).value();
    members.stop(admin, "ueda", 1).value();
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  @BeforeEach
  void open() {
    clock.set(NOW);
    owner.sql("DELETE FROM operation_entry").update();
    browser = new WebClient(app.port());
    browser.logIn("tanaka", Staff.PASSWORD);
  }

  @Test
  @DisplayName("管理者でない担当者も、今日を含む 7 日分を、新しい順に見られる（AC9.1.1、AC9.1.3、BR12.1、BR12.3）")
  void showsLastSevenDays() {
    add("2026-03-30T14:59:59Z", TANAKA, "item.changed", "8 日前");
    add("2026-03-30T15:00:00Z", TANAKA, "item.changed", "7 日目の初め");
    add("2026-04-05T15:00:00Z", Actor.system("check-data"), "check-data.added", "今日の初め");

    var page = browser.get("/operation-log").body();

    assertThat(contentsIn(page)).containsExactly("今日の初め", "7 日目の初め");
    assertThat(page)
        .contains("value=\"2026-03-31\"", "value=\"2026-04-06\"")
        .contains("4月6日 0:00", "この PC の命令", "確認用のデータを追加", "田中", "単品を変更")
        .contains("4月6日 9:20 の内容です");
  }

  @Test
  @DisplayName("期間、担当者、種類のすべてに当てはまるものを示す（AC9.1.4、BR12.3）")
  void filters() {
    add("2026-04-01T00:00:00Z", TANAKA, "item.changed", "田中の変更");
    add("2026-04-02T00:00:00Z", Actor.staff("sato", true), "item.changed", "佐藤の変更");
    add("2026-04-02T01:00:00Z", Actor.system("check-data"), "check-data.added", "命令");

    assertThat(contentsOf("from=2026-04-01&to=2026-04-01")).containsExactly("田中の変更");
    assertThat(contentsOf("from=2026-04-01&to=2026-04-02&staff=sato&kind=item.changed"))
        .containsExactly("佐藤の変更");
    assertThat(contentsOf("from=2026-04-01&to=2026-04-02&staff=_system")).containsExactly("命令");
    assertThat(contentsOf("from=2026-04-01&to=2026-04-02&staff=none")).isEmpty();
    assertThat(contentsOf("from=2026-04-01&to=2026-04-02&kind=none")).isEmpty();
    assertThat(browser.get("/operation-log?staff=none").body())
        .contains("当てはまる記録がありません。期間を広げるか、条件を減らしてください。");
  }

  @Test
  @DisplayName("期間の誤りは、探さずに、入力を残して直し方を示す（BR12.3）")
  void explainsWrongPeriod() {
    var reversed = browser.get("/operation-log?from=2026-04-06&to=2026-04-01");
    assertThat(reversed.statusCode()).isEqualTo(422);
    assertThat(reversed.body()).contains("始めの日は、終わりの日と同じか、前の日にしてください。", "value=\"2026-04-01\"");

    var unreadable = browser.get("/operation-log?from=2026-02-30&to=");
    assertThat(unreadable.statusCode()).isEqualTo(422);
    assertThat(unreadable.body()).contains("日付を入れてください。", "value=\"2026-02-30\"");
    assertThat(browser.get("/operation-log?from=-999999999-01-01&to=2026-04-01").statusCode())
        .isIn(200, 422);
  }

  @Test
  @DisplayName("停止中の人も含む全員と、登録された種類を、選択肢に出す（F21）")
  void offersAllChoices() {
    var page = browser.get("/operation-log").body();

    assertThat(page)
        .contains("佐藤（sato）", "田中（tanaka）", "上田（ueda）（停止中）", "value=\"_system\"")
        .contains("最初の管理者を作成", "仕入先の停止を解除", "店の連絡先を保存", "担当者の停止を解除");
  }

  @Test
  @DisplayName("名前のない種類も隠さず、個人情報が消された記録は、そう示す（BR12.4）")
  void neverHidesEntries() {
    add("2026-04-06T00:00:00Z", TANAKA, "himitsu.unknown", "知らない種類");
    owner.sql("UPDATE operation_entry SET anonymized_at = now() WHERE content = '知らない種類'").update();

    assertThat(browser.get("/operation-log").body())
        .contains("その他の操作", "知らない種類", "個人情報は消されています。")
        .doesNotContain("himitsu");
  }

  @Test
  @DisplayName("50 件ずつに分け、条件を次のページに引き継ぐ（BR12.4）")
  void dividesPages() {
    for (var i = 1; i <= 51; i++) {
      add("2026-04-01T00:00:%02dZ".formatted(i % 60), TANAKA, "item.changed", "記録 " + i);
    }
    var search = "from=2026-04-01&to=2026-04-01&staff=tanaka&kind=item.changed";

    var first = browser.get("/operation-log?" + search);
    var last = browser.get("/operation-log?" + search + "&page=99");

    assertThat(contentsIn(first.body())).hasSize(50).startsWith("記録 51");
    assertThat(first.body().replace("&amp;", "&"))
        .contains("51件中 1〜50件", "/operation-log?" + search + "&page=2");
    assertThat(contentsIn(last.body())).containsExactly("記録 1");
  }

  @Test
  @DisplayName("操作の記録には、見る入口だけがある（AC9.1.2、BR12.2）")
  void hasNoWayToChange() {
    var methods = new ArrayList<String>();
    app.get(RequestMappingHandlerMapping.class)
        .getHandlerMethods()
        .keySet()
        .forEach(mapping -> {
          if (mapping.getPatternValues().stream().anyMatch(one -> one.contains("operation"))) {
            mapping.getMethodsCondition().getMethods().forEach(one -> methods.add(one.name()));
          }
        });

    assertThat(methods).containsExactly("GET");
  }

  private static void add(String time, Actor actor, String kind, String content) {
    clock.set(time);
    app.get(Transactions.class)
        .runInOneTransaction(
            actor,
            () -> {
              app.get(OperationLog.class)
                  .appendEntry(actor, NewEntry.of(kind, "item", "BA001", content));
              return Result.done(content);
            })
        .value();
    clock.set(NOW);
  }

  private List<String> contentsOf(String search) {
    return contentsIn(browser.get("/operation-log?" + search).body());
  }

  private static List<String> contentsIn(String page) {
    return CONTENT.matcher(page).results().map(found -> found.group(1)).toList();
  }
}
