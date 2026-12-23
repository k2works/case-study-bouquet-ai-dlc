package bouquet.staffweb;

import static bouquet.testing.WebClient.locationOf;
import static org.assertj.core.api.Assertions.assertThat;

import bouquet.accounts.StaffMembers;
import bouquet.shared.Actor;
import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.WebClient;
import java.net.http.HttpResponse;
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
@DisplayName("管理者だけの入口と、仮のパスワードの答え（US2.3、US2.4、BR11.1、BR11.8、NFR3.7、NFR3.8、NFR4.7）")
class AdminEntryTest {
  private static final Actor ADMIN = Actor.staff(Staff.SATO, true);
  private static final Pattern SHOWN =
      Pattern.compile("data-testid=\"temporary-password\"[^>]*>([^<]+)<");

  private static JdbcClient owner;
  private static TestApp app;
  private static StaffMembers members;

  private WebClient browser;

  @BeforeAll
  static void start() {
    var database = TestDatabase.migrated();
    owner = database.asOwner();
    app = TestApp.web(database.app(), new TestClock("2026-04-06T00:20:00Z"));
    Staff.createSatoWithPassword(app);
    members = app.get(StaffMembers.class);
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  @BeforeEach
  void open() {
    owner.sql("DELETE FROM login_session").update();
    owner.sql("DELETE FROM staff_member WHERE staff_id <> 'sato'").update();
    Staff.createWithPassword(app, "tanaka", "田中", false);
    browser = new WebClient(app.port());
  }

  // ---- 管理者だけ ----

  @Test
  @DisplayName("担当者の画面と操作は、登録されたすべての入口で、管理者でない人を断る（AC2.3.4、NFR3.7）")
  void refusesEveryEntryToOthers() {
    browser.logIn("tanaka", Staff.PASSWORD);
    browser.get("/basic-info/products");
    var before = members.find(ADMIN, "tanaka").value();
    var checked = 0;
    for (var mapping : app.get(RequestMappingHandlerMapping.class).getHandlerMethods().keySet()) {
      for (var pattern : mapping.getPatternValues()) {
        if (!pattern.startsWith("/staff-members")) {
          continue;
        }
        for (var method : mapping.getMethodsCondition().getMethods()) {
          var path = pattern.replaceAll("\\{[^}]+}", "tanaka");
          var response =
              method.name().equals("GET")
                  ? browser.get(path)
                  : browser.post(path, "staffId", "kato", "name", "加藤", "version", "1");
          assertThat(response.statusCode()).as(method + " " + pattern).isEqualTo(403);
          assertThat(response.body()).contains("この画面は管理者だけが使えます。", "/basic-info/products");
          checked++;
        }
      }
    }

    // 一覧のほかに、登録、変更、停止、解除、仮のパスワードの、開くことと送ること。
    assertThat(checked).isGreaterThanOrEqualTo(11);
    assertThat(members.find(ADMIN, "tanaka").value()).isEqualTo(before);
    assertThat(members.list(ADMIN, 1).value().total()).isEqualTo(2);
  }

  @Test
  @DisplayName("ない場所でも、/staff-members の下なら同じ答えを返し、書き方を変えても通さない")
  void refusesUnknownPlaces() {
    browser.logIn("tanaka", Staff.PASSWORD);

    for (var path : List.of("/staff-members/", "/staff-members/none/here")) {
      assertThat(browser.get(path).statusCode()).as(path).isEqualTo(403);
    }
    for (var path : List.of("//staff-members", "/staff-members;x=1", "/x/../staff-members")) {
      assertThat(browser.get(path).body()).as(path).doesNotContain("担当者を追加する");
    }
  }

  @Test
  @DisplayName("メニューには、管理者にだけ「担当者」を、全員に「操作の記録」を出す")
  void showsMenuToAdminOnly() {
    browser.logIn("tanaka", Staff.PASSWORD);
    assertThat(browser.get("/basic-info/products").body())
        .contains("/operation-log")
        .doesNotContain("/staff-members");

    browser.logIn(Staff.SATO, Staff.PASSWORD);
    assertThat(browser.get("/basic-info/products").body())
        .contains("/operation-log", "/staff-members");
  }

  @Test
  @DisplayName("画面を開いた後に管理者から外された人は、次の操作から断る（NFR3.8）")
  void refusesAfterLosingRights() {
    Staff.createWithPassword(app, "yamada", "山田", true);
    browser.logIn("yamada", Staff.PASSWORD);
    assertThat(browser.get("/staff-members").statusCode()).isEqualTo(200);
    var version = members.find(ADMIN, "yamada").value().version();
    members.change(ADMIN, "yamada", version, "山田", false).value();

    assertThat(browser.post("/staff-members/tanaka/stop", "version", "2").statusCode())
        .isEqualTo(403);
    assertThat(members.find(ADMIN, "tanaka").value().isActive()).isTrue();
  }

  // ---- 仮のパスワード ----

  @Test
  @DisplayName("仮のパスワードは、出す操作への答えにだけ含め、機器に覚えさせない（BR11.8、NFR4.7）")
  void showsTemporaryPasswordOnce() {
    browser.logIn(Staff.SATO, Staff.PASSWORD);
    var form = browser.get("/staff-members/tanaka/temporary-password");

    var answer =
        browser.post("/staff-members/tanaka/temporary-password", "version", versionIn(form));

    assertThat(answer.statusCode()).isEqualTo(200);
    assertThat(answer.headers().firstValue("Cache-Control")).contains("no-store");
    assertThat(answer.headers().allValues("Set-Cookie")).isEmpty();
    assertThat(answer.body()).contains("tanaka", "4月7日 9:20", "この画面を離れると、もう見られません。", "<details");
    var password = passwordIn(answer);
    assertThat(canLogIn("tanaka", password)).isTrue();
    for (var path : List.of("/staff-members", "/staff-members/tanaka/edit", "/operation-log")) {
      assertThat(browser.get(path).body()).doesNotContain(password);
    }
  }

  @Test
  @DisplayName("同じ送信がもう一度届いても出し直さず、先に出したものが使えるまま残る（BR11.7）")
  void keepsFirstPasswordWhenSentAgain() {
    browser.logIn(Staff.SATO, Staff.PASSWORD);
    var version = versionIn(browser.get("/staff-members/tanaka/temporary-password"));
    var first = browser.post("/staff-members/tanaka/temporary-password", "version", version);

    var second = browser.post("/staff-members/tanaka/temporary-password", "version", version);

    assertThat(second.statusCode()).isEqualTo(409);
    assertThat(second.body()).contains("仮のパスワードは、すでに出しています。見られなかったときは、一覧からもう一度出してください。");
    assertThat(canLogIn("tanaka", passwordIn(first))).isTrue();
  }

  @Test
  @DisplayName("停止を解除すると仮のパスワードを示し、停止中の人には出せない（BR11.6、BR11.7）")
  void showsTemporaryPasswordWhenResumed() {
    members.stop(ADMIN, "tanaka", members.find(ADMIN, "tanaka").value().version()).value();
    browser.logIn(Staff.SATO, Staff.PASSWORD);
    var refused = browser.get("/staff-members/tanaka/temporary-password");
    assertThat(refused.statusCode()).isEqualTo(409);
    assertThat(refused.body()).contains("停止中の担当者には出せません。停止を解除すると、仮のパスワードが出ます。");

    var form = browser.get("/staff-members/tanaka/resume");
    var answer = browser.post("/staff-members/tanaka/resume", "version", versionIn(form));

    assertThat(form.body()).contains("新しい仮のパスワードが出ます。前のパスワードは使えません。");
    assertThat(canLogIn("tanaka", passwordIn(answer))).isTrue();
  }

  @Test
  @DisplayName("登録すると仮のパスワードを示し、同じ送信がもう一度届いたら、重なりとして断る（AC2.3.1）")
  void registersMember() {
    browser.logIn(Staff.SATO, Staff.PASSWORD);
    browser.get("/staff-members/new");
    var fields = new String[] {"staffId", "ＫＡＴＯ", "name", "加藤", "isAdmin", "true"};

    var answer = browser.post("/staff-members/new", fields);
    var again = browser.post("/staff-members/new", fields);

    assertThat(canLogIn("kato", passwordIn(answer))).isTrue();
    assertThat(members.find(ADMIN, "kato").value().isAdmin()).isTrue();
    assertThat(again.statusCode()).isEqualTo(422);
    assertThat(again.body()).contains("この担当者IDは使われています。", "value=\"加藤\"");
  }

  @Test
  @DisplayName("停止された人は、次の操作で理由を示され、ログインが終わる（AC2.3.2、BR11.4）")
  void endsStoppedMember() {
    var other = new WebClient(app.port());
    other.logIn("tanaka", Staff.PASSWORD);
    assertThat(other.get("/basic-info/products").statusCode()).isEqualTo(200);
    browser.logIn(Staff.SATO, Staff.PASSWORD);
    var form = browser.get("/staff-members/tanaka/stop");

    var answer = browser.post("/staff-members/tanaka/stop", "version", versionIn(form));

    assertThat(answer.statusCode()).isEqualTo(303);
    assertThat(browser.get(locationOf(answer)).body()).contains("担当者 tanaka を停止しました。");
    var next = other.get("/basic-info/products");
    assertThat(other.get(locationOf(next)).body()).contains("この担当者IDは使えなくなりました。管理者に連絡してください。");
    assertThat(other.cookie("bouquet_pure_staff")).isNull();
  }

  @Test
  @DisplayName("最後の管理者は、停止の確かめを出さずに断り、管理者からも外せない（AC2.3.3、BR11.5）")
  void keepsLastAdmin() {
    browser.logIn(Staff.SATO, Staff.PASSWORD);

    var form = browser.get("/staff-members/sato/stop");
    assertThat(form.statusCode()).isEqualTo(409);
    assertThat(form.body())
        .contains("管理者が 1人だけのため停止できません。")
        .doesNotContain("data-testid=\"confirm\"");
    var version = String.valueOf(members.find(ADMIN, Staff.SATO).value().version());
    assertThat(browser.post("/staff-members/sato/stop", "version", version).body())
        .contains("管理者が 1人だけのため停止できません。");
    var edit = browser.post("/staff-members/sato/edit", "version", version, "name", "佐藤");
    assertThat(edit.statusCode()).isEqualTo(409);
    assertThat(edit.body()).contains("管理者が 1人だけのため、管理者から外せません。");
  }

  private static boolean canLogIn(String staffId, String password) {
    return new WebClient(app.port()).logIn(staffId, password).statusCode() == 303;
  }

  private static String passwordIn(HttpResponse<String> answer) {
    var found = SHOWN.matcher(answer.body());
    assertThat(found.find()).as("仮のパスワードが示されている").isTrue();
    return found.group(1);
  }

  static String versionIn(HttpResponse<String> form) {
    var found = Pattern.compile("name=\"version\" value=\"(\\d+)\"").matcher(form.body());
    assertThat(found.find()).as("読んだときの版がある").isTrue();
    return found.group(1);
  }
}
