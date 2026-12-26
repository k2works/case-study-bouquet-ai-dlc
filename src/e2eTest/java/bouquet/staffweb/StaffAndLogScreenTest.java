package bouquet.staffweb;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import bouquet.accounts.StaffMembers;
import bouquet.testing.Staff;
import com.microsoft.playwright.Page;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.EnumSource;

@Tag("u2")
@DisplayName("担当者と操作の記録の画面（S10、S11、US2.3、US2.4、US9.1、F16 から F21）")
@ParameterizedClass(name = "{0}")
@EnumSource(ScreenTest.Engine.class)
class StaffAndLogScreenTest extends ScreenTest {
  private static final String NEW_PASSWORD = "たなかの 花の 合言葉 2026";

  @BeforeEach
  void removeOthers() {
    var owner = database.asOwner();
    owner.sql("DELETE FROM login_session WHERE account_id <> 'sato'").update();
    owner.sql("DELETE FROM staff_member WHERE staff_id <> 'sato'").update();
  }

  private void logInAs(Page target, String staffId, String password) {
    target.navigate("/login");
    target.getByTestId("staff-id").fill(staffId);
    target.getByTestId("password").fill(password);
    target.getByTestId("log-in").click();
  }

  @Test
  @DisplayName("担当者を登録すると、伏せた仮のパスワードが出て、本人がそれで入れる。離れると見られない（AC2.3.1、AC2.4.4、BR11.8）")
  void registersMember() {
    logIn();
    page.getByText("担当者", new Page.GetByTextOptions().setExact(true)).click();
    at("add").click();
    field("担当者ID (必須)").fill("ＴＡＮＡＫＡ");
    field("氏名 (必須)").fill("田中");
    assertThat(at("save")).hasText("追加して、仮のパスワードを出す");
    save();

    assertThat(at("issued-staff-id")).hasText("tanaka");
    assertThat(at("expires-at")).hasText("4月2日 9:15");
    assertThat(at("temporary-password")).isHidden();
    at("show-temporary-password").click();
    assertThat(at("temporary-password")).isVisible();
    var password = at("temporary-password").textContent();

    at("back").click();
    assertThat(at("row-tanaka").locator("th, td"))
        .hasText(
            new Pattern[] {
              Pattern.compile("^tanaka$"),
              Pattern.compile("^田中$"),
              Pattern.compile("^いいえ$"),
              Pattern.compile("^使用中$"),
              Pattern.compile("直す\\s*仮のパスワード\\s*停止する")
            });
    // 送った結果の画面なので、ブラウザは戻ることを断るか、もう一度送るかを尋ねる。どちらでも見えない。
    page.evaluate("history.back()");
    page.waitForTimeout(300);
    assertThat(settledContent()).doesNotContain(password);

    try (var other = context.browser().newContext(contextOptions())) {
      var tanaka = other.newPage();
      logInAs(tanaka, "tanaka", password);
      tanaka.getByTestId("new-password").fill(NEW_PASSWORD);
      tanaka.getByTestId("new-password-again").fill(NEW_PASSWORD);
      tanaka.getByTestId("decide-password").click();
      assertThat(tanaka.getByTestId("staff-name")).hasText("ログイン中: 田中");
      assertThat(tanaka.locator("nav.menu a"))
          .hasText(
              new String[] {"今日の作業", "在庫予定", "発注", "入荷", "受注", "得意先", "結束と出荷", "基本情報", "操作の記録"});
    }
  }

  /** 遷移の最中は、画面の中身を読めない。荷が重いときに遷移が長引くため、落ち着くまで読み直す。確かめる内容は変えない。 */
  private String settledContent() {
    for (var attempt = 1; ; attempt++) {
      try {
        return page.content();
      } catch (com.microsoft.playwright.PlaywrightException e) {
        if (attempt >= 20 || !String.valueOf(e.getMessage()).contains("navigating")) {
          throw e;
        }
        page.waitForTimeout(250);
      }
    }
  }

  @Test
  @DisplayName("ブラウザが画面をそのまま覚えていても、離れるときに仮のパスワードを消す（BR11.8）")
  void forgetsTemporaryPasswordWhenLeaving() {
    Staff.createWithPassword(app, "tanaka", "田中", false);
    logIn();
    page.navigate("/staff-members/tanaka/temporary-password");
    at("confirm").click();
    at("show-temporary-password").click();
    var password = at("temporary-password").textContent();

    page.evaluate("window.dispatchEvent(new PageTransitionEvent('pagehide', {persisted: true}))");

    assertThat(page.content()).doesNotContain(password);
    assertThat(at("temporary-password")).hasCount(0);
  }

  @Test
  @DisplayName("停止した担当者は、次の操作から使えず、解除すると新しい仮のパスワードが出る（AC2.3.2、F19）")
  void stopsAndResumesMember() {
    Staff.createWithPassword(app, "tanaka", "田中", false);
    try (var other = context.browser().newContext(contextOptions())) {
      var tanaka = other.newPage();
      logInAs(tanaka, "tanaka", Staff.PASSWORD);
      assertThat(tanaka.getByTestId("staff-name")).isVisible();
      logIn();
      page.navigate("/staff-members");
      at("stop-tanaka").click();
      assertThat(at("confirmation")).containsText("担当者ID tanaka / 氏名 田中");
      assertThat(at("confirmation")).containsText("次の操作から使えなくなります。");
      at("confirm").click();
      assertThat(at("notice")).containsText("担当者 tanaka を停止しました。");
      assertThat(at("row-tanaka")).containsText("停止中");
      assertThat(at("temporary-password-tanaka")).hasCount(0);

      tanaka.getByTestId("tab-items").click();
      assertThat(tanaka.getByTestId("message")).hasText("この担当者IDは使えなくなりました。管理者に連絡してください。");
    }

    at("resume-tanaka").click();
    assertThat(at("confirmation")).containsText("新しい仮のパスワードが出ます。前のパスワードは使えません。");
    at("confirm").click();
    assertThat(at("issued-staff-id")).hasText("tanaka");
  }

  @Test
  @DisplayName("最後の管理者の停止は、理由だけを示す。管理者から外すことも断り、入力を残す（AC2.3.3、BR11.5）")
  void keepsLastAdmin() {
    logIn();
    page.navigate("/staff-members");
    at("stop-sato").click();
    assertThat(at("refusal")).containsText("管理者が 1人だけのため停止できません。");
    assertThat(at("confirm")).hasCount(0);
    at("cancel").click();

    at("edit-sato").click();
    at("isAdmin").uncheck();
    save();
    assertThat(at("error-summary")).containsText("管理者が 1人だけのため、管理者から外せません。");
    assertThat(at("isAdmin")).not().isChecked();
  }

  @Test
  @DisplayName("氏名を変えられ、自分を管理者から外すと、基本情報へ進む（F18）")
  void changesMember() {
    Staff.createWithPassword(app, "tanaka", "田中", true);
    logInAs(page, "tanaka", Staff.PASSWORD);
    page.waitForURL("**/basic-info/products");
    page.navigate("/staff-members/tanaka/edit");
    at("name").fill("田中 花子");
    save();
    assertThat(at("notice")).containsText("担当者 tanaka を変更しました。");
    assertThat(at("row-tanaka")).containsText("田中 花子");

    at("edit-tanaka").click();
    at("isAdmin").uncheck();
    save();
    assertThat(page).hasURL(Pattern.compile("/basic-info/products"));
    assertThat(at("notice")).containsText("管理者から外れました。");
    assertThat(page.locator("nav.menu a"))
        .hasText(new String[] {"今日の作業", "在庫予定", "発注", "入荷", "受注", "得意先", "結束と出荷", "基本情報", "操作の記録"});
  }

  @Test
  @DisplayName("仮のパスワードを出す前に、本人の依頼かを確かめる。自分に出すと、ログインし直しになる（AC2.4.2、F20）")
  void issuesTemporaryPassword() {
    Staff.createWithPassword(app, "tanaka", "田中", true);
    logInAs(page, "tanaka", Staff.PASSWORD);
    page.waitForURL("**/basic-info/products");
    page.navigate("/staff-members");
    at("temporary-password-tanaka").click();
    assertThat(at("confirmation")).containsText("前のパスワードは、すぐに使えなくなります。");
    assertThat(at("confirmation")).containsText("本人からの依頼であることを確かめましたか。");
    assertThat(at("confirmation")).containsText("自分のログインも終わります。");
    assertThat(at("confirm")).hasText("tanaka の仮のパスワードを出す");
    at("confirm").click();

    at("show-temporary-password").click();
    var password = at("temporary-password").textContent();
    at("back").click();
    assertThat(page).hasURL(Pattern.compile("/login"));
    logInAs(page, "tanaka", password);
    page.waitForURL("**/password**");
    assertThat(app.get(StaffMembers.class).find(SATO, "tanaka").value().isActive()).isTrue();
  }

  @Test
  @DisplayName("操作の記録を、新しい順に見て、条件で探し、戻る操作で前の結果に戻れる（AC9.1.1、AC9.1.4、F21）")
  void searchesOperationLog() {
    addItem("BA001", "バラ 赤", addSupplier("花の市場"), 3);
    logIn();
    page.getByText("操作の記録", new Page.GetByTextOptions().setExact(true)).click();
    assertThat(at("seen-at")).hasText("4月1日 9:15 の内容です");
    assertThat(at("from")).hasValue("2026-03-26");
    assertThat(at("to")).hasValue("2026-04-01");
    assertThat(at("entry")).hasCount(2);
    assertThat(at("entry").first().locator("th, td").nth(0)).hasText("4月1日 9:15");
    assertThat(at("entry").first().locator("th, td").nth(1)).hasText("佐藤");
    assertThat(at("entry").first().locator("th, td").nth(2)).hasText("単品を登録");
    assertThat(at("entry").first().locator("th, td").nth(3)).hasText("単品 BA001");
    assertThat(at("entry").first()).containsText("名称: バラ 赤");

    at("kind").selectOption("仕入先を登録");
    at("staff").selectOption("佐藤（sato）");
    at("search").click();
    assertThat(at("entry")).hasCount(1);
    assertThat(at("entry")).containsText("花の市場");
    assertThat(page).hasURL(Pattern.compile("staff=sato&kind=supplier.registered"));

    at("staff").selectOption("この PC の命令");
    at("search").click();
    assertThat(at("empty")).hasText("当てはまる記録がありません。期間を広げるか、条件を減らしてください。");
    page.goBack();
    assertThat(at("entry")).hasCount(1);
    at("refresh").click();
    assertThat(at("kind")).hasValue("supplier.registered");
    assertThat(page.locator("main button:visible")).hasText(new String[] {"探す"});

    at("from").fill("2026-04-02");
    at("search").click();
    assertThat(at("error-summary")).containsText("始めの日は、終わりの日と同じか、前の日にしてください。");
    assertThat(at("error-summary")).isFocused();
    assertThat(at("from")).hasValue("2026-04-02");
  }
}
