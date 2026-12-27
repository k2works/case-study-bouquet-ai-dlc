package bouquet.privacy.backup;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("外の命令の起動（引数の並び、環境の値、標準エラーは 4 KB、上限で止める。NFR4.16、NFR9.16）")
class ProcessToolRunnerTest {
  private final ProcessToolRunner runner = new ProcessToolRunner();

  private static ToolCall call(Duration timeout, String... command) {
    return new ToolCall(List.of(command), Map.of("SECRET_VALUE", "abc"), timeout, null, null);
  }

  @Test
  @DisplayName("終了番号と標準エラーを返す。値は環境でだけ渡す")
  void returnsExitCodeAndStderr() throws IOException, InterruptedException {
    var result =
        runner.run(call(Duration.ofSeconds(10), "sh", "-c", "echo \"$SECRET_VALUE\" >&2; exit 3"));

    assertThat(result.exitCode()).isEqualTo(3);
    assertThat(result.stderr()).isEqualTo("abc\n");
    assertThat(result.succeeded()).isFalse();
  }

  @Test
  @DisplayName("標準エラーは 4 KB までしか持たない。多く出す命令も止まらない")
  void limitsStderr() throws IOException, InterruptedException {
    var result =
        runner.run(
            call(Duration.ofSeconds(20), "sh", "-c", "head -c 200000 /dev/zero | tr '\\0' x >&2"));

    assertThat(result.succeeded()).isTrue();
    assertThat(result.stderr()).hasSize(ProcessToolRunner.STDERR_LIMIT);
  }

  @Test
  @DisplayName("上限を超えたら止めて、timedOut で返す")
  void stopsAtTimeout() throws IOException, InterruptedException {
    var result = runner.run(call(Duration.ofMillis(300), "sleep", "30"));

    assertThat(result.timedOut()).isTrue();
    assertThat(result.succeeded()).isFalse();
  }
}
