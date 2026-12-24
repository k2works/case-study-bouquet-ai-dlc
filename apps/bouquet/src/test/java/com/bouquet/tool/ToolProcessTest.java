package com.bouquet.tool;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestPostgres;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;

/**
 * 道具の入口を、別のプロセスとして、本物の標準入力と標準出力で動かして確かめます（NFR5.39、NFR8.60、NFR8.61）。
 *
 * <p>Spring の起動の表示やログが、結果の行の前に標準出力へ出ないことは、同じプロセスのテストでは確かめられないので、ここで確かめます。
 */
@Tag("u7")
class ToolProcessTest extends DatabaseTest {

  private static final long LIMIT_SECONDS = 60;

  @Autowired private Environment environment;

  @Test
  void 結果の行が標準出力の最初に出て_ログは標準エラーに出て_終了の状態が断りの_1_になる() throws Exception {
    Finished finished =
        launch(databaseSettings(), "<ignored>\n", "deactivateStaff", "nobody@example.com");

    assertThat(finished.exit()).isEqualTo(1);
    assertThat(finished.standardOutput().lines().toList()).containsExactly("結果: 断り：NOT_FOUND");
    assertThat(finished.standardError())
        .contains("kind=tool operation=deactivateStaff result=REFUSED reason=NOT_FOUND")
        .contains("requestId=");
    assertThat(finished.standardOutput() + finished.standardError())
        .doesNotContain("nobody@example.com", "<ignored>");
  }

  @Test
  void 成功は終了の状態_0_で_パスワードは標準入力から渡す() throws Exception {
    String password = "reiyou-no-aikotoba-1";

    Finished finished =
        launch(
            databaseSettings(),
            password + "\n" + password + "\n",
            "addStaff",
            "例 花子",
            "hanako@example.com",
            "FLORIST");

    assertThat(finished.exit()).isZero();
    assertThat(finished.firstLine()).isEqualTo("結果: 成功");
    assertThat(countOf("accounts.staff_member")).isEqualTo(1);
    assertThat(finished.standardOutput() + finished.standardError())
        .doesNotContain(password, "hanako@example.com", "例 花子");
  }

  @Test
  void データベースに届かないときは_結果の行_故障を出し_終了の状態_2_で終わる() throws Exception {
    Map<String, String> settings = databaseSettings();
    settings.put("SPRING_DATASOURCE_URL", "jdbc:postgresql://127.0.0.1:1/bouquet");

    Finished finished = launch(settings, "", "deactivateStaff", "nobody@example.com");

    assertThat(finished.exit()).isEqualTo(2);
    assertThat(finished.firstLine()).isEqualTo("結果: 故障");
    // 接続は起動の中で確かめられるので、起動の故障として残る
    assertThat(finished.standardError()).contains("kind=fault operation=startup");
    assertThat(finished.standardOutput() + finished.standardError())
        .doesNotContain("nobody@example.com", TestPostgres.LOGIN_FAILURE_KEY);
  }

  @Test
  void 起動の設定が足りないときも_結果の行_故障が最初に出て_設定の値は出ない() throws Exception {
    Map<String, String> settings = databaseSettings();
    settings.put("BOUQUET_LOGIN_FAILURE_KEY", "short");

    Finished finished = launch(settings, "", "deactivateStaff", "nobody@example.com");

    assertThat(finished.exit()).isEqualTo(2);
    assertThat(finished.firstLine()).isEqualTo("結果: 故障");
    assertThat(finished.standardOutput() + finished.standardError()).doesNotContain("short");
  }

  private Map<String, String> databaseSettings() {
    Map<String, String> settings = new java.util.HashMap<>();
    settings.put("SPRING_DATASOURCE_URL", environment.getRequiredProperty("spring.datasource.url"));
    settings.put(
        "SPRING_DATASOURCE_USERNAME",
        environment.getRequiredProperty("spring.datasource.username"));
    settings.put(
        "SPRING_DATASOURCE_PASSWORD",
        environment.getRequiredProperty("spring.datasource.password"));
    settings.put(TestPostgres.LOGIN_FAILURE_KEY_SETTING, TestPostgres.LOGIN_FAILURE_KEY);
    return settings;
  }

  private static Finished launch(
      Map<String, String> settings, String standardInput, String... arguments)
      throws IOException, InterruptedException {
    String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
    List<String> command =
        new java.util.ArrayList<>(
            List.of(
                java,
                "-Dfile.encoding=UTF-8",
                "-cp",
                System.getProperty("java.class.path"),
                ToolMain.class.getName()));
    command.addAll(List.of(arguments));
    ProcessBuilder builder = new ProcessBuilder(command);
    builder.environment().putAll(settings);
    Process process = builder.start();
    CompletableFuture<byte[]> error =
        CompletableFuture.supplyAsync(() -> readAll(process.getErrorStream()));
    CompletableFuture<byte[]> output =
        CompletableFuture.supplyAsync(() -> readAll(process.getInputStream()));
    try (var in = process.getOutputStream()) {
      in.write(standardInput.getBytes(StandardCharsets.UTF_8));
    }
    if (!process.waitFor(LIMIT_SECONDS, TimeUnit.SECONDS)) {
      process.destroyForcibly();
      throw new IllegalStateException("道具の入口が、時間内に終わりませんでした");
    }
    return new Finished(
        process.exitValue(),
        new String(output.join(), StandardCharsets.UTF_8),
        new String(error.join(), StandardCharsets.UTF_8));
  }

  private static byte[] readAll(java.io.InputStream stream) {
    try (stream) {
      return stream.readAllBytes();
    } catch (IOException failure) {
      throw new java.io.UncheckedIOException(failure);
    }
  }

  /** 別のプロセスの結果です。 */
  private record Finished(int exit, String standardOutput, String standardError) {

    String firstLine() {
      return standardOutput.lines().findFirst().orElse("");
    }
  }
}
