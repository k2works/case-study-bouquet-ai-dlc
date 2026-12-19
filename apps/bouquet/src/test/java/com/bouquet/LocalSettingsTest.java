package com.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 準備の操作（setupDev）が、手元の設定の足りない項目だけを足すことを確かめます（NFR4.11）。
 *
 * <p>ビルドの定義を一時フォルダーへ写し、そこで操作を動かします。本物の .env.local には触れません。失敗しても、設定の値は出しません。
 */
@Tag("u2")
class LocalSettingsTest {

  private static final String KEY = "BOUQUET_LOGIN_FAILURE_KEY";
  private static final String DATABASE = "BOUQUET_DB_PASSWORD";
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
  private Path settings;

  @BeforeEach
  void ビルドの定義を写す() throws IOException {
    for (String name : BUILD_FILES) {
      Path copy = folder.resolve(name);
      Files.createDirectories(copy.getParent());
      Files.copy(Path.of(name), copy);
    }
    settings = folder.resolve(".env.local");
  }

  @Test
  void 設定がなければ_見本のすべての項目を_本人だけが読める形で作る() throws IOException {
    String output = createLocalSettings();

    Map<String, String> created = read();
    assertThat(created.keySet())
        .isEqualTo(items(folder.resolve(".env.example")).keySet())
        .contains(KEY);
    assertSecret(created.get(DATABASE).length() >= 24);
    assertSecret(Base64.getDecoder().decode(created.get(KEY)).length == 32);
    assertOnlyOwnerCanRead();
    assertNoValueIn(output);
  }

  @Test
  void 足りない項目だけを末尾に足し_今ある行は_1_文字も変えない() throws IOException {
    // 注意書き、見本にない項目、並びの違い、最後の改行がないことも、そのまま残す
    String old =
        "# 自分の注意書き\r\nMY_ITEM = 1\n\nBOUQUET_SHOP_PHONE=00-1111-2222\n"
            + "#BOUQUET_LOGIN_FAILURE_KEY=\nBOUQUET_DB_PASSWORD=rei-no-aikotoba";
    write(old);

    String output = createLocalSettings();

    String now = Files.readString(settings);
    assertSecret(now.startsWith(old + "\n"));
    String added = now.substring(old.length() + 1);
    assertThat(added.lines().map(line -> line.substring(0, line.indexOf('='))))
        .containsExactly(
            "BOUQUET_STAFF_ALL_PASSWORD",
            "BOUQUET_STAFF_ORDER_CLERK_PASSWORD",
            "BOUQUET_STAFF_PURCHASER_PASSWORD",
            "BOUQUET_STAFF_FLORIST_PASSWORD",
            KEY,
            "BOUQUET_SHOP_HOURS");
    assertSecret(added.endsWith("\n"));
    assertSecret(Base64.getDecoder().decode(read().get(KEY)).length == 32);
    assertOnlyOwnerCanRead();
    assertThat(output).contains(KEY, "BOUQUET_STAFF_ALL_PASSWORD").doesNotContain(DATABASE);
    assertNoValueIn(output);
  }

  @Test
  void 二回目は何も変えず_鍵の行を消すと新しい鍵を作る() throws IOException {
    createLocalSettings();
    byte[] first = Files.readAllBytes(settings);

    assertThat(createLocalSettings()).contains("足りない項目はありません");
    assertSecret(Arrays.equals(first, Files.readAllBytes(settings)));

    String oldKey = read().get(KEY);
    write(
        Files.readAllLines(settings).stream()
            .filter(line -> !line.startsWith(KEY))
            .collect(Collectors.joining("\n", "", "\n")));
    createLocalSettings();
    assertSecret(!read().get(KEY).equals(oldKey));
    assertSecret(Base64.getDecoder().decode(read().get(KEY)).length == 32);
  }

  @Test
  void 途中のファイルを残さない() throws IOException {
    write("BOUQUET_DB_PASSWORD=rei-no-aikotoba\n");

    createLocalSettings();

    try (Stream<Path> files = Files.list(folder)) {
      assertThat(files.map(file -> file.getFileName().toString()))
          .filteredOn(name -> name.startsWith(".env"))
          .containsExactlyInAnyOrder(".env.example", ".env.local");
    }
  }

  /** 操作を動かし、画面に出た文章を返します。 */
  private String createLocalSettings() throws IOException {
    Process process =
        new ProcessBuilder(
                folder.resolve("gradlew").toString(),
                "--project-dir",
                folder.toString(),
                "--offline",
                "--console=plain",
                "-Dorg.gradle.daemon.idletimeout=30000",
                "createLocalSettings")
            .redirectErrorStream(true)
            .start();
    String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    assertThat(process.onExit().join().exitValue()).as(output).isZero();
    return output;
  }

  private void write(String text) throws IOException {
    Files.deleteIfExists(settings);
    Files.createFile(
        settings,
        PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
    Files.writeString(settings, text);
  }

  private Map<String, String> read() throws IOException {
    return items(settings);
  }

  private static Map<String, String> items(Path file) throws IOException {
    return Files.readAllLines(file).stream()
        .filter(line -> line.contains("=") && !line.startsWith("#"))
        .map(line -> line.split("=", 2))
        .collect(Collectors.toMap(item -> item[0].strip(), item -> item[1].strip()));
  }

  private void assertOnlyOwnerCanRead() throws IOException {
    assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(settings)))
        .isEqualTo("rw-------");
  }

  /** 作った値が画面に出ていないことです。 */
  private void assertNoValueIn(String output) throws IOException {
    for (Map.Entry<String, String> item : read().entrySet()) {
      if (item.getKey().endsWith("_PASSWORD") || item.getKey().equals(KEY)) {
        assertSecret(!output.contains(item.getValue()));
      }
    }
  }

  /** 値を失敗の文章に出さないように、合っているかどうかだけを確かめます。 */
  private static void assertSecret(boolean matched) {
    assertThat(matched).as("設定の中身（値は出しません）").isTrue();
  }
}
