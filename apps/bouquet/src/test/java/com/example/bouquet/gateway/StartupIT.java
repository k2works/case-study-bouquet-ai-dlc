package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.bouquet.RunningApp;
import com.example.bouquet.TestPasswords;
import com.example.bouquet.bootstrap.DatabaseFile;
import com.example.bouquet.bootstrap.OldShapes;
import com.example.bouquet.bootstrap.PerfSeed;
import com.example.bouquet.bootstrap.StaffSeed;
import com.zaxxer.hikari.HikariDataSource;
import java.io.BufferedReader;
import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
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

  /** U2 で決めた表の形の番号。U6 は表の形を変えていない（NFR13.6）。 */
  private static final int SHAPE_OF_UNIT2 = 5;

  /** U3 で決めた表の形の番号（RD29）。 */
  private static final int SHAPE_OF_UNIT3 = 6;

  private static final ZoneId TOKYO = ZoneId.of("Asia/Tokyo");
  private static final Pattern PROJECTION_ROW =
      Pattern.compile("(?s)data-testid=\"projection-row\">(.*?)</tr>");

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
  @Tag("u8")
  @DisplayName("試験の道具：穏やかに止めると、アプリは終わりの手順を動かして番号 0 で終わり、データのファイルをすぐに開き直せる（Q35）")
  void stopsGracefully() {
    StaffSeed.insertSampleData(varDir);
    for (int time = 0; time < 3; time++) {
      RunningApp app = RunningApp.start(varDir, port);

      assertThat(app.stop()).isZero();

      assertThat(app.output()).doesNotContain("\tat ");
      assertThat(PerfSeed.orderNumbers(varDir)).hasSize(StaffSeed.SAMPLE_ORDERS);
      assertThat(PerfSeed.orderChannels(varDir)).hasSize(StaffSeed.SAMPLE_ORDERS);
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
  @Tag("u7")
  @DisplayName("アプリが動いている間は、再設定も停止も、尋ねる前に止めてからと示して終わる（BR36.4）")
  void refusesStaffCommandsWhileRunning() {
    String password = StaffSeed.register(varDir, "hanako", "架空 花子");
    try (RunningApp running = RunningApp.start(varDir, port)) {
      for (String name : List.of("reset-password", "disable-staff")) {
        RunningApp command = RunningApp.launch(varDir, port, Map.of(), name);
        assertThat(command.waitForExit()).as(name).isEqualTo(1);
        assertThat(command.output())
            .as(name)
            .contains("アプリを止めてから動かしてください")
            .doesNotContain("ログイン名: ", "\tat ");
      }

      EntryClient client = new EntryClient(port);
      client.login("hanako", password);
      assertThat(client.get(ORDERS).statusCode()).as(running.output()).isEqualTo(200);
    }
  }

  @Test
  @Tag("u7")
  @DisplayName("コマンドの後ろに値が付いていれば、受け取らずに、使える指定を示して終わる（BR36.4）")
  void refusesValuesAfterCommand() {
    String secret = "MARK-" + TestPasswords.random(12);
    for (String name : List.of("reset-password", "disable-staff", "register-staff")) {
      RunningApp command = RunningApp.launch(varDir, port, Map.of(), name, "hanako", secret);

      assertThat(command.waitForExit()).as(name).isEqualTo(1);
      assertThat(command.output())
          .as(name)
          .contains("使える指定は", "reset-password", "disable-staff")
          .doesNotContain(secret, "ログイン名: ");
    }
  }

  @Test
  @Tag("u7")
  @DisplayName("本番の jar は、時刻を変える起動の引数を受け取らずに、使える指定を示して終わる（NFR7.5、TSD-14）")
  void refusesClockArguments() {
    for (String argument :
        List.of(
            "--bouquet.clock=2030-01-01T00:00:00Z",
            "--spring.main.sources=clock",
            "advance-clock")) {
      RunningApp command = RunningApp.launch(varDir, port, Map.of(), argument);

      assertThat(command.waitForExit()).as(argument).isEqualTo(1);
      assertThat(command.output()).as(argument).contains("使える指定は").doesNotContain("開くアドレス");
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
  @Tag("u6")
  @Tag("u3")
  @DisplayName(
      "U2 の形（番号 5）で作り、U2 の列だけで行を入れたデータのファイルで起動すると、作り直さずに形の番号 6 に移り、中身が残り、在庫推移が開く（NFR13.6、NFR13.7）")
  void opensProjectionOnFileOfUnit2() throws IOException {
    // 試験のデータは、組み立てたものの置き場所に作る
    Path unit2Dir = Files.createTempDirectory(Path.of("target"), "u2-shape-").toAbsolutePath();
    // 表は、U2 から U6 の形の作り方の写しで作る（U3 の Q1）
    OldShapes.createShapeFive(unit2Dir);
    LocalDate today = LocalDate.now(TOKYO);
    OffsetDateTime counted = OffsetDateTime.now(TOKYO).withNano(0);
    try (HikariDataSource dataSource = DatabaseFile.dataSource(unit2Dir)) {
      JdbcClient client = JdbcClient.create(dataSource);
      assertThat(shapeVersion(client)).isEqualTo(SHAPE_OF_UNIT2);
      insertRowsOfUnit2(client, today, counted);
    }
    try (RunningApp app = RunningApp.start(unit2Dir, port)) {
      assertThat(app.output()).doesNotContain("作り直");
    }
    try (HikariDataSource dataSource = DatabaseFile.dataSource(unit2Dir)) {
      assertThat(shapeVersion(JdbcClient.create(dataSource))).isEqualTo(SHAPE_OF_UNIT3);
    }
    // スタッフは、移し替えたあとのファイルに入れる
    String password = StaffSeed.register(unit2Dir, "hanako", "架空 花子");

    EntryClient client = new EntryClient(port);
    try (RunningApp app = RunningApp.start(unit2Dir, port)) {
      assertThat(client.login("hanako", password).statusCode()).as(app.output()).isEqualTo(303);
      HttpResponse<String> response = client.get("/staff/projection");

      assertThat(response.statusCode()).as(app.output()).isEqualTo(200);
      // 昨日入荷の 30 本は 4 日後まで使える。明日の出庫 5 本、2 日後の入荷予定 20 本、5 日後に残りの 25 本が廃棄
      assertThat(EntryClient.texts(PROJECTION_ROW, response.body()))
          .containsExactly(
              "U2 のバラ 30 25 45 45 45 20 廃棄 25 20 "
                  + DateTimeFormatter.ofPattern("M/d HH:mm").format(counted));
    }

    try (HikariDataSource dataSource = DatabaseFile.dataSource(unit2Dir)) {
      JdbcClient reopened = JdbcClient.create(dataSource);
      assertThat(shapeVersion(reopened)).isEqualTo(SHAPE_OF_UNIT3);
      assertThat(reopened.sql("SELECT name FROM material").query(String.class).list())
          .containsExactly("U2 のバラ");
      assertThat(reopened.sql("SELECT quantity FROM planned_arrival").query(Integer.class).list())
          .containsExactly(20);
      assertThat(reopened.sql("SELECT order_number FROM orders").query(String.class).list())
          .containsExactly("A-0001");
    }
  }

  private static int shapeVersion(JdbcClient client) {
    return client.sql("SELECT version FROM schema_version").query(Integer.class).single();
  }

  /** U2 の表に、U2 のときからある列だけを書いて、架空の行を入れる。 */
  private static void insertRowsOfUnit2(JdbcClient client, LocalDate today, OffsetDateTime at) {
    client
        .sql(
            """
            INSERT INTO material (material_id, name, shelf_life_days, version)
            VALUES ('u2-rose', 'U2 のバラ', 5, 1)
            """)
        .update();
    client
        .sql(
            """
            INSERT INTO stock (material_id, counted_at, changed_at, version)
            VALUES ('u2-rose', :at, :at, 1)
            """)
        .param("at", at)
        .update();
    client
        .sql("INSERT INTO lot (material_id, arrived_on, quantity) VALUES ('u2-rose', :on, 30)")
        .param("on", today.minusDays(1))
        .update();
    client
        .sql(
            """
            INSERT INTO arrival_plan (material_id, changed_at, version)
            VALUES ('u2-rose', :at, 1)
            """)
        .param("at", at)
        .update();
    client
        .sql(
            """
            INSERT INTO planned_arrival (arrival_id, material_id, expected_on, quantity)
            VALUES ('u2-arrival', 'u2-rose', :on, 20)
            """)
        .param("on", today.plusDays(2))
        .update();
    client
        .sql(
            """
            INSERT INTO orders (
              order_number, submission_key, channel, ordered_at, delivery_date, shipping_date,
              recipient_name, recipient_address, recipient_phone, message,
              customer_name, customer_phone, customer_email, bouquet_id, bouquet_name, price,
              status)
            VALUES (
              'A-0001', 'u2-submission', 'web', :at, :delivery, :shipping,
              '見本 一郎', '架空県見本市 1-2-3', '000-0000-0000', NULL,
              '見本 花子', '000-0000-0001', NULL, 'u2-bouquet', 'U2 の花束', 5500,
              'accepted')
            """)
        .param("at", at)
        .param("delivery", today.plusDays(2))
        .param("shipping", today.plusDays(1))
        .update();
    client
        .sql(
            """
            INSERT INTO required_material (order_number, material_id, quantity)
            VALUES ('A-0001', 'u2-rose', 5)
            """)
        .update();
    client.sql("UPDATE order_number_counter SET last_number = 1").update();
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
