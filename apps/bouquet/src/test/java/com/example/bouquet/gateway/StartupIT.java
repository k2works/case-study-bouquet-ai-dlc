package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.bouquet.RunningApp;
import com.example.bouquet.bootstrap.DatabaseFile;
import com.example.bouquet.bootstrap.StaffSeed;
import com.zaxxer.hikari.HikariDataSource;
import java.io.BufferedReader;
import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.simple.JdbcClient;

@Tag("u1")
@DisplayName("組み立てたアプリの起動")
class StartupIT {

  private static final String REGISTER = "register-staff";
  private static final String RESET = "reset";
  private static final String ORDERS = "/staff/orders";

  @TempDir Path varDir;
  @TempDir Path otherVarDir;

  private final int port = RunningApp.freePort();

  @Test
  @DisplayName("起動し直すと、全員がログアウトしている")
  void endsEverySessionAtStart() {
    String password = StaffSeed.register(varDir, "hanako", "架空 花子");
    EntryClient client = new EntryClient(port);
    try (RunningApp app = RunningApp.start(varDir, port)) {
      client.login("hanako", password);
      assertThat(client.get(ORDERS).statusCode()).as(app.output()).isEqualTo(200);
    }

    try (RunningApp app = RunningApp.start(varDir, port)) {
      assertThat(client.get(ORDERS).statusCode()).as(app.output()).isEqualTo(303);
    }
  }

  @Test
  @DisplayName("環境変数で待ち受ける場所を広げようとしても、127.0.0.1 だけで待ち受ける")
  void listensOnlyInsideThePc() throws IOException {
    String outside = InetAddress.getLocalHost().getHostAddress();
    assertThat(outside).isNotEqualTo("127.0.0.1");
    try (RunningApp app = RunningApp.start(varDir, port, Map.of("SERVER_ADDRESS", "0.0.0.0"))) {
      assertThatThrownBy(() -> new Socket(outside, port).close())
          .as(app.output())
          .isInstanceOf(IOException.class);
    }
  }

  @Test
  @EnabledOnOs(OS.WINDOWS)
  @DisplayName("アプリの待ち受けは画面の 1 つだけで、H2 の接続の口も管理画面も開いていない（NFR6.2）")
  void opensNoOtherPort() throws IOException, InterruptedException {
    try (RunningApp app = RunningApp.start(varDir, port)) {
      // 画面からデータのファイルを使ったあとの状態で見る
      assertThat(new EntryClient(port).get("/").statusCode()).as(app.output()).isEqualTo(200);

      assertThat(listeningAddresses(app.pid())).containsExactly("127.0.0.1:" + port);
    }
  }

  @Test
  @DisplayName("試験の道具：強制で止めたあとは、記録のファイルをすぐに消せる")
  void releasesFilesAfterForcedStop() throws IOException {
    for (int time = 0; time < 3; time++) {
      RunningApp.start(varDir, port).close();

      Files.delete(varDir.resolve("log").resolve("bouquet.log"));
    }
  }

  @Test
  @DisplayName("アプリが動いている間は、登録も 2 つめの起動も、止めてからと示して終わる")
  void refusesSecondProgram() {
    try (RunningApp running = RunningApp.start(varDir, port)) {
      RunningApp command = RunningApp.launch(varDir, port, Map.of(), REGISTER);
      assertThat(command.waitForExit()).isEqualTo(1);
      assertThat(command.output()).contains("アプリを止めてから動かしてください").doesNotContain("\tat ");

      RunningApp second = RunningApp.launch(varDir, RunningApp.freePort(), Map.of());
      assertThat(second.waitForExit()).isEqualTo(1);
      assertThat(second.output()).contains("アプリを止めてから動かしてください").doesNotContain("\tat ");

      assertThat(new EntryClient(port).get("/staff/login").statusCode())
          .as(running.output())
          .isEqualTo(200);
    }
  }

  @Test
  @DisplayName("番号が使われていれば、番号と変え方を示して終わる")
  void explainsUsedPort() {
    try (RunningApp running = RunningApp.start(varDir, port)) {
      RunningApp second = RunningApp.launch(otherVarDir, port, Map.of());

      assertThat(second.waitForExit()).as(running.output()).isEqualTo(1);
      assertThat(second.output()).contains(port + " 番は", "BOUQUET_PORT").doesNotContain("\tat ");
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "　 "})
  @DisplayName("店の連絡先が空なら、足りない設定の名前を示して終わる")
  void explainsMissingShopContact(String contact) {
    RunningApp app = RunningApp.launch(varDir, port, Map.of("BOUQUET_SHOP_CONTACT", contact));

    assertThat(app.waitForExit()).isEqualTo(1);
    assertThat(app.output()).contains("BOUQUET_SHOP_CONTACT").doesNotContain("\tat ");
  }

  @Test
  @DisplayName("表の形の番号が違えば、作り直すように示して終わる")
  void explainsWrongSchema() {
    try (HikariDataSource dataSource = DatabaseFile.dataSource(varDir)) {
      JdbcClient client = JdbcClient.create(dataSource);
      client.sql("CREATE TABLE schema_version (version INT PRIMARY KEY)").update();
      client.sql("INSERT INTO schema_version VALUES (0)").update();
    }

    RunningApp app = RunningApp.launch(varDir, port, Map.of());

    assertThat(app.waitForExit()).isEqualTo(1);
    assertThat(app.output()).contains("データを作り直してください").doesNotContain("\tat ");
  }

  @Test
  @DisplayName("アプリが動いている間は、作り直さず、止めてからと示して終わる（NFR13.2）")
  void refusesResetWhileRunning() {
    String password = StaffSeed.register(varDir, "hanako", "架空 花子");
    try (RunningApp running = RunningApp.start(varDir, port)) {
      RunningApp command = RunningApp.launch(varDir, port, Map.of(), RESET);
      assertThat(command.waitForExit()).isEqualTo(1);
      assertThat(command.output()).contains("アプリを止めてから動かしてください").doesNotContain("\tat ");

      EntryClient client = new EntryClient(port);
      client.login("hanako", password);
      assertThat(client.get(ORDERS).statusCode()).as(running.output()).isEqualTo(200);
    }
  }

  @Test
  @DisplayName("端末につながっていなければ、作り直さずに終わる")
  void refusesResetWithoutTerminal() {
    StaffSeed.register(varDir, "hanako", "架空 花子");

    RunningApp command = RunningApp.launch(varDir, port, Map.of(), RESET);

    assertThat(command.waitForExit()).isEqualTo(1);
    assertThat(command.output()).contains("スタッフ 1 人", "確かめられないため、作り直しませんでした");
  }

  @Test
  @DisplayName("端末につながっていなければ、登録せずに終わる")
  void refusesRegistrationWithoutTerminal() {
    RunningApp command = RunningApp.launch(varDir, port, Map.of(), REGISTER);

    assertThat(command.waitForExit()).isEqualTo(1);
    assertThat(command.output()).contains("打った文字を隠せないため、登録しませんでした");
  }

  /** 決めたプログラムが待ち受けている場所を、TCP の IPv4 と IPv6、UDP のすべてから取り出す。 */
  private static List<String> listeningAddresses(long pid)
      throws IOException, InterruptedException {
    Process netstat = new ProcessBuilder("netstat", "-ano").redirectErrorStream(true).start();
    List<String> lines;
    try (BufferedReader output = netstat.inputReader()) {
      lines = output.lines().toList();
    }
    assertThat(netstat.waitFor()).as("netstat の終わり方").isZero();
    // 列は、種類、こちらの場所、相手の場所、（TCP だけ）状態、PID。待ち受けは、相手の番号が 0 か「*」になる
    return lines.stream()
        .map(line -> line.strip().split("\\s+"))
        .filter(columns -> columns.length >= 4)
        .filter(columns -> columns[columns.length - 1].equals(String.valueOf(pid)))
        .filter(columns -> columns[2].endsWith(":0") || columns[2].equals("*:*"))
        .map(columns -> columns[1])
        .toList();
  }
}
