package com.bouquet.tool;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.testing.BrokenInsert;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestAccounts;
import com.bouquet.tool.ToolSession.Run;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;

/** 道具の入口を、同じプロセスで確かめます（BR30.2、BR30.3、BR37.1、NFR5.41、NFR6.20、NFR8.60、NFR10.26〜NFR10.28）。 */
@Tag("u7")
class ToolEntranceTest extends DatabaseTest {

  private static final String PASSWORD = "reiyou-no-aikotoba-1";

  @Autowired private Environment environment;
  @Autowired private TestAccounts testAccounts;

  private ToolSession tool;

  @BeforeEach
  void 道具の入口を用意する() {
    tool = ToolSession.of(environment);
  }

  @Test
  void パスワード_2_行が一致すれば_スタッフを追加し_結果の行が最初に出る() {
    Run run =
        tool.run(
            PASSWORD + "\n" + PASSWORD + "\n", "addStaff", "例 花子", "hanako@example.com", "FLORIST");

    assertThat(run.exit()).isZero();
    assertThat(run.resultLine()).isEqualTo("結果: 成功");
    assertThat(countOf("accounts.staff_member")).isEqualTo(1);
  }

  @Test
  void パスワードが確認と合わなければ_何も変えず_断る() {
    Run run =
        tool.run(
            PASSWORD + "\n" + PASSWORD + "x\n",
            "addStaff",
            "例 花子",
            "hanako@example.com",
            "FLORIST");

    assertThat(run.exit()).isEqualTo(1);
    assertThat(run.resultLine()).isEqualTo("結果: 断り：INVALID_INPUT");
    assertThat(countOf("accounts.staff_member")).isZero();
  }

  @Test
  void 標準入力が_1_行も読めないときは_何も変えず_断る() {
    Run run = tool.run("", "addStaff", "例 花子", "hanako@example.com", "FLORIST");

    assertThat(run.resultLine()).isEqualTo("結果: 断り：INVALID_INPUT");
    assertThat(countOf("accounts.staff_member")).isZero();
  }

  @Test
  void 氏名と電話番号の_2_行で_登録済みの値と比べ_一致しないときも_断りではない() {
    testAccounts.customer("例 太郎", "taro@example.com");

    Run same = tool.run("例 太郎\n０００－００００－０００１\n", "verifyCustomer", "taro@example.com");
    Run different = tool.run("例 次郎\n000-0000-0001\n", "verifyCustomer", "taro@example.com");

    assertThat(same.exit()).isZero();
    assertThat(same.lines()).containsExactly("結果: 成功", "照合: 一致した");
    assertThat(different.exit()).isZero();
    assertThat(different.lines()).containsExactly("結果: 成功", "照合: 一致しない");
  }

  @Test
  void 氏名か電話番号の行が足りなければ_断る() {
    Run run = tool.run("例 太郎\n", "verifyCustomer", "taro@example.com");

    assertThat(run.exit()).isEqualTo(1);
    assertThat(run.resultLine()).isEqualTo("結果: 断り：INVALID_INPUT");
  }

  @Test
  void 断りは_理由の名前を示し_終了の状態_1_になる() {
    Run run = tool.run("", "deactivateStaff", "nobody@example.com");

    assertThat(run.exit()).isEqualTo(1);
    assertThat(run.resultLine()).isEqualTo("結果: 断り：NOT_FOUND");
  }

  @Test
  void 未知の操作の名前は_断り_案内に入れられた値を書き写さない() {
    Run run = tool.run("", "dropEverything-xyz", "secret-value-123");

    assertThat(run.exit()).isEqualTo(1);
    assertThat(run.resultLine()).isEqualTo("結果: 断り：INVALID_INPUT");
    assertThat(run.everything()).doesNotContain("dropEverything-xyz", "secret-value-123");
  }

  @Test
  void 引数の数が違えば_断り_案内に入れられた値を書き写さない() {
    Run run = tool.run("", "deactivateStaff", "taro@example.com", "extra-value-456");

    assertThat(run.exit()).isEqualTo(1);
    assertThat(run.resultLine()).isEqualTo("結果: 断り：INVALID_INPUT");
    assertThat(run.everything()).doesNotContain("taro@example.com", "extra-value-456");
  }

  @Test
  void 必須の引数が空なら_断り_形の誤りの値も書き写さない() {
    Run empty = tool.run("", "deactivateStaff", "");
    Run badOrder = tool.run("", "eraseOrder", "abc-order", "recipient");
    Run badTarget = tool.run("", "eraseOrder", "1", "nobody-target");

    assertThat(List.of(empty, badOrder, badTarget))
        .allSatisfy(run -> assertThat(run.resultLine()).isEqualTo("結果: 断り：INVALID_INPUT"));
    assertThat(badOrder.everything()).doesNotContain("abc-order");
    assertThat(badTarget.everything()).doesNotContain("nobody-target");
  }

  @Test
  void 故障は_結果の行_故障_終了の状態_2_で_値はどこにも出ない() {
    try (var _ = new BrokenInsert(jdbc, "accounts.staff_member", "true")) {
      Run run =
          tool.run(
              PASSWORD + "\n" + PASSWORD + "\n",
              "addStaff",
              "例 花子",
              "hanako@example.com",
              "FLORIST");

      assertThat(run.exit()).isEqualTo(2);
      assertThat(run.resultLine()).isEqualTo("結果: 故障");
      assertThat(run.everything())
          .doesNotContain(PASSWORD, "例 花子", "hanako@example.com", "$argon2");
    }
    assertThat(countOf("accounts.staff_member")).isZero();
  }

  @Test
  void 出力にもログにも_パスワード_氏名_メールアドレスは出ない() {
    testAccounts.customer("例 太郎", "taro@example.com");

    List<Run> runs =
        List.of(
            tool.run(
                PASSWORD + "\n" + PASSWORD + "\n",
                "addStaff",
                "例 花子",
                "hanako@example.com",
                "FLORIST"),
            tool.run(
                PASSWORD + "\n" + PASSWORD + "\n",
                "addStaff",
                "例 花子",
                "hanako@example.com",
                "FLORIST"),
            tool.run("例 太郎\n000-0000-0001\n", "verifyCustomer", "taro@example.com"),
            tool.run("", "deactivateStaff", "hanako@example.com"));

    assertThat(runs)
        .allSatisfy(run ->
            assertThat(run.everything())
                .doesNotContain(
                    PASSWORD,
                    "例 花子",
                    "例 太郎",
                    "hanako@example.com",
                    "taro@example.com",
                    "000-0000-0001"));
  }

  @Test
  void 操作が終わるたびに_ログは_1_行で_問い合わせ番号を持ち_個人の値を持たない() {
    Run done =
        tool.run(
            PASSWORD + "\n" + PASSWORD + "\n", "addStaff", "例 花子", "hanako@example.com", "FLORIST");

    List<String> toolLines =
        done.logLines().stream().filter(line -> line.startsWith("kind=tool")).toList();
    assertThat(toolLines).hasSize(1);
    assertThat(toolLines.getFirst())
        .startsWith("kind=tool operation=addStaff result=SUCCESS")
        .matches("kind=tool operation=addStaff result=SUCCESS reason=- staff=\\d+");
    assertThat(done.events())
        .filteredOn(event -> event.getFormattedMessage().startsWith("kind=tool"))
        .allSatisfy(event -> assertThat(event.getMDCPropertyMap()).containsKey("requestId"));
  }

  @Test
  void 断りは_故障に入らず_ログの結果の欄で_故障と分かれる() {
    Run refused = tool.run("", "deactivateStaff", "nobody@example.com");

    assertThat(refused.logLines())
        .contains("kind=tool operation=deactivateStaff result=REFUSED reason=NOT_FOUND")
        .noneMatch(line -> line.startsWith("kind=fault"));
  }

  @Test
  void 想定外の故障は_操作の名前と例外の種類と場所と処理の番号を残し_文面は残さない() {
    try (var _ = new BrokenInsert(jdbc, "accounts.staff_member", "true")) {
      Run run =
          tool.run(
              PASSWORD + "\n" + PASSWORD + "\n",
              "addStaff",
              "例 花子",
              "hanako@example.com",
              "FLORIST");

      List<String> faultLines =
          run.logLines().stream().filter(line -> line.startsWith("kind=fault")).toList();
      assertThat(faultLines).hasSize(1);
      assertThat(faultLines.getFirst()).contains("operation=addStaff", "type=", "at=com.bouquet.");
      assertThat(run.logLines()).noneMatch(line -> line.startsWith("kind=tool"));
      assertThat(run.events())
          .filteredOn(event -> event.getFormattedMessage().startsWith("kind=fault"))
          .allSatisfy(event -> assertThat(event.getMDCPropertyMap()).containsKey("requestId"));
      assertThat(run.events()).allSatisfy(event -> assertThat(event.getThrowableProxy()).isNull());
    }
  }

  @Test
  void 故障の行の次に_次にできることを示し_値は書き写さない() {
    try (var _ = new BrokenInsert(jdbc, "accounts.staff_member", "true")) {
      Run run =
          tool.run(
              PASSWORD + "\n" + PASSWORD + "\n",
              "addStaff",
              "例 花子",
              "hanako@example.com",
              "FLORIST");

      assertThat(run.lines()).hasSizeGreaterThan(1);
      assertThat(run.lines().get(1)).contains("もう一度実行");
    }
  }
}
