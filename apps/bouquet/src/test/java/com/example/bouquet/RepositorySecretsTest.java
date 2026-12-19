package com.example.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** リポジトリのファイルに、秘密らしい文字がないことを確かめる（NFR5.2）。git の過去の内容は調べない。 */
@Tag("u1")
@DisplayName("リポジトリに秘密がない")
class RepositorySecretsTest {

  /** 形で見分けられる鍵。 */
  private static final List<String> KEYS =
      List.of(
          "BEGIN ([A-Z]+ )*PRIVATE KEY",
          "(AKIA|ASIA)[0-9A-Z]{16}",
          "gh[pousr]_[A-Za-z0-9]{36}",
          "github_pat_[A-Za-z0-9_]{22}",
          "sk-ant-[A-Za-z0-9_-]{20}",
          "xox[abprs]-[0-9A-Za-z-]{10}",
          "AIza[0-9A-Za-z_-]{35}",
          "dotenv://:key_[0-9a-f]{16}");

  /** 秘密を表す名前に、8 文字以上の決まった文字を入れている行。 */
  private static final String WRITTEN_SECRET =
      "(password|passwd|secret|token|api_?key)[a-z_]*[\"']? *[=:] *[\"'][^\"'$<{ ]{8,}[\"']";

  @Test
  @DisplayName("git に入るすべてのファイルに、鍵の形の文字がない")
  void hasNoKeys() throws Exception {
    assertThat(filesWith(Path.of("."), KEYS, List.of("--untracked"), ":/")).isEmpty();
  }

  @Test
  @DisplayName("アプリ、運用のコマンド、手順書に、パスワードなどを直接書いた行がない")
  void hasNoWrittenSecrets() throws Exception {
    assertThat(
            filesWith(
                Path.of("."),
                List.of(WRITTEN_SECRET),
                List.of("--untracked", "-i"),
                ":/apps",
                ":/ops",
                ":/docs/operation",
                ":/gulpfile.js"))
        .isEmpty();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "-----BEGIN RSA PRIVATE@ KEY-----",
        "AKIA@ABCDEFGHIJKLMNOP",
        "ghp_@abcdefghijklmnopqrstuvwxyz0123456789",
        "sk-ant-@abcdefghijklmnopqrstuvwxyz",
        "dotenv://:key_@0123456789abcdef",
        "password@ = \"abcdefgh\"",
        "\"apiKey@\": \"abcdefgh\""
      })
  @DisplayName("秘密らしい文字を書いたファイルを見つける")
  void findsPlantedSecrets(String text, @TempDir Path folder) throws Exception {
    // このファイルが自分の検査に当たらないように、@ で切って書いてある
    Files.writeString(folder.resolve("planted.txt"), text.replace("@", ""));
    List<String> patterns = new ArrayList<>(KEYS);
    patterns.add(WRITTEN_SECRET);

    assertThat(filesWith(folder, patterns, List.of("--no-index", "-i"), "."))
        .containsExactly("planted.txt");
  }

  /** 当たったファイルの名前だけを返す。秘密そのものを試験の結果に出さない。 */
  private static List<String> filesWith(
      Path folder, List<String> patterns, List<String> options, String... paths)
      throws IOException, InterruptedException {
    List<String> command = new ArrayList<>(List.of("git", "grep", "-lIE"));
    command.addAll(options);
    // Windows では引用符を含む引数が崩れるので、探す形は引数ではなく入力で渡す
    command.addAll(List.of("-f", "-", "--"));
    command.addAll(List.of(paths));
    Process git = new ProcessBuilder(command).directory(folder.toFile()).start();
    try (OutputStream input = git.getOutputStream()) {
      input.write((String.join("\n", patterns) + "\n").getBytes(StandardCharsets.UTF_8));
    }
    List<String> files =
        new String(git.getInputStream().readAllBytes(), StandardCharsets.UTF_8).lines().toList();
    String problem = new String(git.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
    // git grep は、見つかれば 0、見つからなければ 1 で終わる
    assertThat(git.waitFor()).as("git grep の失敗：%s", problem).isBetween(0, 1);
    return files;
  }
}
