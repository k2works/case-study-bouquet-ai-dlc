package com.bouquet.shared;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.testing.DatabaseTest;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** 操作者の確認を分けた入口と、段に分けた入口が、断ったときと故障のときに残すものを確かめます（NFR8.7、NFR8.10）。 */
@Tag("u2")
@ExtendWith(OutputCaptureExtension.class)
class EntranceFormsTest extends DatabaseTest {

  @Autowired private Entrance entrance;

  @Test
  void 確認が通って業務も成功したら_両方が残る() {
    Result<String> result =
        entrance.run("test.gate", () -> saved("確認"), operator -> saved(operator + "の業務"));

    assertThat(result).isEqualTo(Result.ok("確認の業務"));
    assertThat(names()).containsExactlyInAnyOrder("確認", "確認の業務");
  }

  @Test
  void 業務が断ったら_確認の分だけが残る(CapturedOutput output) {
    Result<String> result =
        entrance.run(
            "test.gate",
            () -> saved("確認"),
            operator -> saved("業務").then(value -> Result.refused(RefusalReason.INVALID_INPUT)));

    assertThat(result).isEqualTo(Result.refused(RefusalReason.INVALID_INPUT));
    assertThat(names()).containsExactly("確認");
    assertThat(linesOf(output, "kind=refusal")).hasSize(1);
  }

  @Test
  void 確認が断ったら_業務は動かず_確認が書いたものだけが残る() {
    Result<String> result =
        entrance.run(
            "test.gate",
            () -> saved("確認").then(value -> Result.<String>refused(RefusalReason.ROLE_MISSING)),
            operator -> saved("業務"));

    assertThat(result).isEqualTo(Result.refused(RefusalReason.ROLE_MISSING));
    assertThat(names()).containsExactly("確認");
  }

  @Test
  void 故障したら_確認の分も残らず_1_回だけ記録する(CapturedOutput output) {
    Result<String> result =
        entrance.run(
            "test.gate",
            () -> saved("確認"),
            operator -> {
              saved("業務");
              throw new IllegalStateException("ひみつの文章");
            });

    assertThat(result).isEqualTo(Result.failed());
    assertThat(names()).isEmpty();
    assertThat(linesOf(output, "kind=fault")).hasSize(1);
    assertThat(output).doesNotContain("ひみつの文章");
  }

  @Test
  @Tag("u3")
  void 業務の例外を断りに変えたら_確認の分だけが残り_断りを_1_回だけ記録する(CapturedOutput output) {
    Result<String> result =
        entrance.run(
            "test.translate",
            () -> saved("確認"),
            operator -> saved("業務").then(value -> saved("業務")),
            failure ->
                ViolatedConstraint.nameIn(failure)
                    .filter("item_name_key"::equals)
                    .map(_ -> Result.refused(RefusalReason.INVALID_INPUT)));

    assertThat(result).isEqualTo(Result.refused(RefusalReason.INVALID_INPUT));
    assertThat(names()).containsExactly("確認");
    assertThat(linesOf(output, "kind=refusal")).hasSize(1);
    assertThat(output).doesNotContain("kind=fault");
  }

  @Test
  @Tag("u3")
  void 断りに変えられない業務の例外は_故障にして_確認の分も残さない(CapturedOutput output) {
    Result<String> result =
        entrance.run(
            "test.translate",
            () -> saved("確認"),
            operator -> saved("確認"),
            failure -> Optional.empty());

    assertThat(result).isEqualTo(Result.failed());
    assertThat(names()).isEmpty();
    assertThat(linesOf(output, "kind=fault")).hasSize(1);
  }

  @Test
  @Tag("u3")
  void 確認の例外は_断りに変えない() {
    Result<String> result =
        entrance.run(
            "test.translate",
            () -> {
              throw new IllegalStateException("確認の故障");
            },
            operator -> saved("業務"),
            failure -> Optional.of(Result.refused(RefusalReason.INVALID_INPUT)));

    assertThat(result).isEqualTo(Result.failed());
  }

  @Test
  void 操作者の確認と業務で_使う接続は_1_本だけである() {
    Result<Integer> result =
        entrance.run(
            "test.gate",
            () -> saved("確認"),
            operator -> {
              saved("業務");
              return Result.ok(connectionsInUse());
            });

    assertThat(result).isEqualTo(Result.ok(1));
    assertThat(connectionsInUse()).isZero();
  }

  @Test
  void 段はそれぞれ保存され_後の段の故障では消えず_1_回だけ記録する(CapturedOutput output) {
    Result<String> result =
        entrance.runInSteps(
            "test.steps",
            steps -> {
              steps.save(() -> saved("段 1"));
              return steps.save(() -> {
                saved("段 2");
                throw new IllegalStateException("段 2 の故障");
              });
            },
            failure -> Optional.empty());

    assertThat(result).isEqualTo(Result.failed());
    assertThat(names()).containsExactly("段 1");
    assertThat(linesOf(output, "kind=fault")).hasSize(1);
  }

  @Test
  void 段と段の間は_接続を持たない() {
    Result<Integer> result =
        entrance.runInSteps(
            "test.steps",
            steps -> {
              int during =
                  steps.save(() -> {
                    saved("段 1");
                    return connectionsInUse();
                  });
              assertThat(during).isEqualTo(1);
              return Result.ok(connectionsInUse());
            },
            failure -> Optional.empty());

    assertThat(result).isEqualTo(Result.ok(0));
  }

  @Test
  void 段に分けた入口の断りは_保存した段を残し_1_回だけ記録する(CapturedOutput output) {
    Result<String> result =
        entrance.runInSteps(
            "test.steps",
            steps -> {
              steps.save(() -> saved("段 1"));
              return Result.refused(RefusalReason.CREDENTIALS_MISMATCH);
            },
            failure -> Optional.empty());

    assertThat(result).isEqualTo(Result.refused(RefusalReason.CREDENTIALS_MISMATCH));
    assertThat(names()).containsExactly("段 1");
    assertThat(linesOf(output, "kind=refusal")).hasSize(1);
  }

  /** 名前を付けた行を 1 つ保存します。 */
  private Result<String> saved(String name) {
    jdbc.update(
        """
        insert into catalog.item (name, shelf_life_days, purchase_unit, lead_time_days, supplier_name)
        values (?, 5, 10, 2, 'A 生花')
        """,
        name);
    return Result.ok(name);
  }

  private List<String> names() {
    return jdbc.queryForList("select name from catalog.item", String.class);
  }

  private static List<String> linesOf(CapturedOutput output, String text) {
    return output.getAll().lines().filter(line -> line.contains(text)).toList();
  }
}
