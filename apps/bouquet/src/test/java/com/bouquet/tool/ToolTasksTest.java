package com.bouquet.tool;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 運用の Gradle のタスク 7 つの定義を確かめます（NFR11.20、infrastructure-specification.md のタスクの入力）。
 *
 * <p>タスクを動かして操作することはしません（手順書の実機の確かめが受け持ちます）。定義が読めること、決まった名前と引数があること、渡す環境変数が決まった 3 つだけであることを確かめます。
 */
@Tag("u7")
class ToolTasksTest {

  private static final List<String> TASKS =
      List.of(
          "addStaff",
          "deactivateStaff",
          "resetPassword",
          "verifyCustomer",
          "eraseCustomer",
          "eraseOrder",
          "checkErased");

  private static final List<String> BUILD_FILES =
      List.of(
          "build.gradle.kts",
          "settings.gradle.kts",
          "gradle.properties",
          "gradle.lockfile",
          "buildscript-gradle.lockfile",
          "settings-gradle.lockfile",
          ".env.example",
          "gradlew",
          "gradle/libs.versions.toml",
          "gradle/wrapper/gradle-wrapper.jar",
          "gradle/wrapper/gradle-wrapper.properties");

  @TempDir private Path folder;

  @Test
  void タスク_7_つは_bouquet_の組にあり_名前は操作の名前と同じ() throws IOException {
    for (String name : BUILD_FILES) {
      Path copy = folder.resolve(name);
      Files.createDirectories(copy.getParent());
      Files.copy(Path.of(name), copy);
    }

    String output = gradle("tasks", "--all", "--group", "bouquet");

    assertThat(TASKS)
        .allSatisfy(task -> assertThat(output).containsPattern("(?m)^" + task + " - "));
  }

  @Test
  void タスクは_標準入力をつなぎ_渡す環境変数は決まった_3_つだけ() throws IOException {
    String definition = toolDefinition();

    assertThat(definition).contains("standardInput = System.`in`");
    assertThat(definition).contains("com.bouquet.tool.ToolMain");
    assertThat(definition).contains("args(name)");
    assertThat(environmentNames(definition))
        .containsExactlyInAnyOrder(
            "SPRING_PROFILES_ACTIVE", "BOUQUET_DB_PASSWORD", "BOUQUET_LOGIN_FAILURE_KEY");
    // パスワードを環境変数にも、引数の -P にも持たない（NFR4.15）
    assertThat(definition).doesNotContain("\"password\"", "\"confirm");
  }

  @Test
  void タスクの引数の名前と順は_設計の表のとおり() throws IOException {
    // 改行と字下げの違いに左右されないように、空白を 1 つにそろえて比べる
    String definition = toolDefinition().replaceAll("\\s+", " ").replace("( ", "(");

    assertThat(definition)
        .contains("operation(\"addStaff\"", "\"name\", \"email\", \"roles\"")
        .contains("operation(\"deactivateStaff\"", "\"email\"")
        .contains("operation(\"resetPassword\"", "\"kind\", \"email\"")
        .contains("operation(\"verifyCustomer\"")
        .contains("operation(\"eraseCustomer\"")
        .contains("operation(\"eraseOrder\"", "\"order\", \"target\"")
        .contains("operation(\"checkErased\"", "\"customerId\", \"orders\", \"target\"");
    assertThat(TASKS).allSatisfy(task -> assertThat(definition).contains("\"" + task + "\""));
  }

  private static String toolDefinition() throws IOException {
    String build = Files.readString(Path.of("build.gradle.kts"), StandardCharsets.UTF_8);
    int start = build.indexOf("// ---- 手順書の道具");
    assertThat(start).as("手順書の道具の節").isGreaterThanOrEqualTo(0);
    int end = build.indexOf("\n// ----", start + 1);
    return build.substring(start, end < 0 ? build.length() : end);
  }

  private static List<String> environmentNames(String definition) {
    Matcher matcher = Pattern.compile("environment\\(\"([A-Z_]+)\"").matcher(definition);
    List<String> names = new java.util.ArrayList<>();
    while (matcher.find()) {
      names.add(matcher.group(1));
    }
    return names.stream().distinct().toList();
  }

  private String gradle(String... arguments) throws IOException {
    List<String> command =
        new java.util.ArrayList<>(
            List.of(
                folder.resolve("gradlew").toString(),
                "--project-dir",
                folder.toString(),
                "--offline",
                "--console=plain",
                "-Dorg.gradle.daemon.idletimeout=30000"));
    command.addAll(List.of(arguments));
    Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
    String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    assertThat(process.onExit().join().exitValue()).as(output).isZero();
    return output;
  }
}
