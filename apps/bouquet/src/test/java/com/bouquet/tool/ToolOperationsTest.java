package com.bouquet.tool;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.ErasureScenes;
import com.bouquet.testing.TestAccounts;
import com.bouquet.tool.ToolSession.Run;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;

/** 消去、確かめ、再設定、停止の操作を、道具の入口から確かめます（BR31.2、BR32.1、BR33.1、BR34.1、BR35.1、BR37.1）。 */
@Tag("u7")
class ToolOperationsTest extends DatabaseTest {

  // 道具は本物の時計で今日を決めるので、遠い過去と遠い未来の日付を使う
  private static final LocalDate PAST = LocalDate.of(2020, 1, 1);
  private static final LocalDate FUTURE = LocalDate.of(2099, 1, 1);

  private static final String PASSWORD = "atarashii-aikotoba-1";
  private static final String BOTH_LINES = PASSWORD + "\n" + PASSWORD + "\n";

  @Autowired private Environment environment;
  @Autowired private TestAccounts testAccounts;

  private ToolSession tool;
  private ErasureScenes scenes;

  @BeforeEach
  void 道具の入口を用意する() {
    tool = ToolSession.of(environment);
    scenes = new ErasureScenes(jdbc);
  }

  @Test
  void 会員を消すと_番号と受注の注文番号を返し_確かめは残りなしと答える() {
    testAccounts.customer("例 太郎", "taro@example.com");
    long customerId = customerId("taro@example.com");
    long past = scenes.webOrder(customerId, "ACCEPTED", PAST, "おめでとう");

    Run erased = tool.run("", "eraseCustomer", "taro@example.com");

    assertThat(erased.exit()).isZero();
    assertThat(erased.lines()).containsExactly("結果: 成功", "会員の番号: " + customerId, "受注: " + past);
    Run checked = tool.run("", "checkErased", "" + customerId, "" + past, "");
    assertThat(checked.lines()).containsExactly("結果: 成功", "残り: なし");
    assertThat(tool.run("", "eraseCustomer", "taro@example.com").resultLine())
        .isEqualTo("結果: 断り：NOT_FOUND");
  }

  @Test
  void 受注のない会員を消すと_受注はなしと返す() {
    testAccounts.customer("例 太郎", "taro@example.com");

    Run erased = tool.run("", "eraseCustomer", "taro@example.com");

    assertThat(erased.lines().getLast()).isEqualTo("受注: なし");
  }

  @Test
  void 出荷日が今日以降の受注済があれば_何も消さず_注文番号を示す() {
    testAccounts.customer("例 太郎", "taro@example.com");
    long open = scenes.webOrder(customerId("taro@example.com"), "ACCEPTED", FUTURE, "おめでとう");

    Run refused = tool.run("", "eraseCustomer", "taro@example.com");

    assertThat(refused.exit()).isEqualTo(1);
    assertThat(refused.lines()).containsExactly("結果: 断り：OPEN_ORDER_EXISTS", "注文番号: " + open);
    assertThat(refused.logLines()).anyMatch(line -> line.contains("orders=" + open));
  }

  @Test
  void 受注を消す_対象の誤りと_会員の受注の注意は_断る() {
    testAccounts.customer("例 太郎", "taro@example.com");
    long web = scenes.webOrder(customerId("taro@example.com"), "ACCEPTED", PAST, "おめでとう");
    long phone = scenes.phoneOrder("ACCEPTED", PAST, "おめでとう");

    assertThat(tool.run("", "eraseOrder", "" + web, "recipient").resultLine()).isEqualTo("結果: 成功");
    assertThat(tool.run("", "eraseOrder", "" + web, "both").resultLine())
        .isEqualTo("結果: 断り：INVALID_INPUT");
    assertThat(tool.run("", "eraseOrder", "" + phone, "orderer").resultLine()).isEqualTo("結果: 成功");
    assertThat(tool.run("", "eraseOrder", "" + phone, "everyone").resultLine())
        .isEqualTo("結果: 断り：INVALID_INPUT");
    assertThat(tool.run("", "eraseOrder", "abc", "both").resultLine())
        .isEqualTo("結果: 断り：INVALID_INPUT");
    assertThat(tool.run("", "eraseOrder", "999999", "both").resultLine())
        .isEqualTo("結果: 断り：NOT_FOUND");
  }

  @Test
  void 受注の残りは_場所の名前だけを出し_値は出さない() {
    long phone = scenes.phoneOrder("ACCEPTED", PAST, "おめでとう");

    Run remaining = tool.run("", "checkErased", "", "" + phone, "both");

    assertThat(remaining.exit()).isZero();
    assertThat(remaining.resultLine()).isEqualTo("結果: 成功");
    assertThat(remaining.lines()).anyMatch(line -> line.startsWith("残っている: "));
    assertThat(remaining.everything())
        .doesNotContain(ErasureScenes.ORDERER, ErasureScenes.PHONE, ErasureScenes.ADDRESS);
    assertThat(tool.run("", "checkErased", "", "", "").resultLine())
        .isEqualTo("結果: 断り：INVALID_INPUT");
    assertThat(tool.run("", "checkErased", "x", "1", "").resultLine())
        .isEqualTo("結果: 断り：INVALID_INPUT");
  }

  @Test
  void 会員のパスワードを再設定すると_新しいパスワードが使える() {
    testAccounts.customer("例 太郎", "taro@example.com");

    Run reset = tool.run(BOTH_LINES, "resetPassword", "customer", "taro@example.com");

    assertThat(reset.exit()).isZero();
    assertThat(reset.lines().getFirst()).isEqualTo("結果: 成功");
    assertThat(reset.lines().getLast()).startsWith("アカウントの番号: ");
    assertThat(reset.everything()).doesNotContain(PASSWORD);
  }

  @Test
  void 再設定の誤りは断る() {
    testAccounts.customer("例 太郎", "taro@example.com");

    assertThat(tool.run(BOTH_LINES, "resetPassword", "visitor", "taro@example.com").resultLine())
        .isEqualTo("結果: 断り：INVALID_INPUT");
    assertThat(tool.run(BOTH_LINES, "resetPassword", "customer", "nobody@example.com").resultLine())
        .isEqualTo("結果: 断り：NOT_FOUND");
    assertThat(
            tool.run(PASSWORD + "\nちがう\n", "resetPassword", "customer", "taro@example.com")
                .resultLine())
        .isEqualTo("結果: 断り：INVALID_INPUT");
    assertThat(tool.run("", "resetPassword", "staff", "taro@example.com").resultLine())
        .isEqualTo("結果: 断り：INVALID_INPUT");
  }

  @Test
  void スタッフを停止し_最後の_1_人は断る() {
    tool.run(BOTH_LINES, "addStaff", "例 花子", "hanako@example.com", "FLORIST");
    tool.run(BOTH_LINES, "addStaff", "例 次郎", "jiro@example.com", "PURCHASER,PURCHASER");

    assertThat(tool.run("", "deactivateStaff", "hanako@example.com").resultLine())
        .isEqualTo("結果: 成功");
    assertThat(tool.run("", "deactivateStaff", "jiro@example.com").resultLine())
        .isEqualTo("結果: 断り：LAST_ACTIVE_STAFF");
    assertThat(tool.run("", "deactivateStaff", "nobody@example.com").resultLine())
        .isEqualTo("結果: 断り：NOT_FOUND");
  }

  @Test
  void 役割の誤りは_誤りの行を返す() {
    Run run = tool.run(BOTH_LINES, "addStaff", "例 花子", "hanako@example.com", "BOSS");

    assertThat(run.resultLine()).isEqualTo("結果: 断り：INVALID_INPUT");
    assertThat(run.lines()).contains("誤り: roles FORMAT");
  }

  private long customerId(String email) {
    return jdbc.queryForObject(
        "select customer_id from accounts.customer where email = ?", Long.class, email);
  }
}
