package com.bouquet.shared;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.testing.DatabaseTest;
import java.util.Optional;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** 画面用の入口の 2 段（保存のまとまりと、故障の扱い）を確かめます（BR1.2、BR1.5、NFR10.1）。 */
@Tag("u1")
@ExtendWith(OutputCaptureExtension.class)
class EntranceTest extends DatabaseTest {

  @Autowired private Entrance entrance;

  @Test
  void 成功したら保存が残る() {
    Result<String> result =
        entrance.run(
            "test.save",
            () -> {
              insertItem();
              return Result.ok("保存した");
            });

    assertThat(result).isEqualTo(Result.ok("保存した"));
    assertThat(countItems()).isEqualTo(1);
  }

  @Test
  void 断ったら保存を取り消し_操作と理由だけをログに残す(CapturedOutput output) {
    Result<String> result =
        entrance.run(
            "test.refuse",
            () -> {
              insertItem();
              return Result.refused(RefusalReason.NOT_FOUND);
            });

    assertThat(result).isEqualTo(Result.refused(RefusalReason.NOT_FOUND));
    assertThat(countItems()).isZero();
    assertThat(output).contains("kind=refusal", "operation=test.refuse", "reason=NOT_FOUND");
  }

  @Test
  void 故障したら保存を取り消し_文章を除いてログに_1_回だけ残す(CapturedOutput output) {
    Result<String> result =
        entrance.run(
            "test.fail",
            () -> {
              insertItem();
              jdbc.update(
                  "insert into catalog.bouquet (name, price, sale_status) values ('ひみつの名前', 0, 'ON_SALE')");
              return Result.ok("届かない");
            });

    assertThat(result).isEqualTo(Result.failed());
    assertThat(countItems()).isZero();
    assertThat(output.getAll().lines().filter(line -> line.contains("kind=fault"))).hasSize(1);
    assertThat(output)
        .contains("operation=test.fail", "type=DataIntegrityViolationException", "sqlState=23514")
        .contains("at=com.bouquet.shared.EntranceTest")
        .doesNotContain("ひみつの名前");
  }

  @Test
  void 見分けられる例外は_故障でなく断りに変える(CapturedOutput output) {
    Result<String> refused = Result.refused(RefusalReason.INVALID_INPUT);

    Result<String> result =
        entrance.runInSteps(
            "test.translate",
            steps -> {
              throw new IllegalStateException("重なり");
            },
            failure -> Optional.of(refused));

    assertThat(result).isEqualTo(refused);
    assertThat(output).contains("kind=refusal").doesNotContain("kind=fault");
  }

  private void insertItem() {
    jdbc.update(
        """
        insert into catalog.item (name, shelf_life_days, purchase_unit, lead_time_days, supplier_name)
        values ('赤バラ', 5, 10, 2, 'A 生花')
        """);
  }

  private int countItems() {
    return jdbc.queryForObject("select count(*) from catalog.item", Integer.class);
  }
}
