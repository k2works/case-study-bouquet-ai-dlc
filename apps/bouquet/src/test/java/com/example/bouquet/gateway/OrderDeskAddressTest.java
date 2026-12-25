package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URLEncoder;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** S2 のアドレスの値を、どんな値でも決まりの値に直し、故障にしないこと（SD29、SD30、SD31）。 */
@Tag("u5")
@DisplayName("S2 受注一覧のアドレスの値")
class OrderDeskAddressTest extends EntryTestApp {

  private static final String ORDERS = "/staff/orders";
  private static final List<String> NAMES =
      List.of("scope", "deliveryDate", "shippingDate", "page", "order");

  /** どの値にも送る、読めないか、意味のない値。 */
  private static final List<String> ODD_VALUES =
      List.of(
          "",
          "abc",
          "<>&\"'",
          "' OR '1'='1",
          "<script>alert(1)</script>",
          "x".repeat(1_000),
          "12345678901234567890",
          "-1",
          "2026-02-30");

  /** 日付の欄にだけ送る、端の年と、桁の足りない日。 */
  private static final List<String> EDGE_DATES =
      List.of(
          "0000-01-01",
          "1999-12-31",
          "3000-01-01",
          "9999-12-31",
          "+10000-01-01",
          "-999999999-01-01",
          "2026-2-1");

  private EntryClient client;

  @BeforeEach
  void logIn() {
    String name = "orders-address-" + System.nanoTime();
    client = newClient();
    client.login(name, registerStaff(name));
  }

  static Stream<Arguments> oddValues() {
    Stream<Arguments> every =
        NAMES.stream().flatMap(name -> ODD_VALUES.stream().map(value -> Arguments.of(name, value)));
    Stream<Arguments> dates =
        Stream.of("deliveryDate", "shippingDate")
            .flatMap(name -> EDGE_DATES.stream().map(value -> Arguments.of(name, value)));
    return Stream.concat(every, dates);
  }

  @ParameterizedTest(name = "{0}={1}")
  @MethodSource("oddValues")
  @DisplayName("どの値でも、答えは 200 か 404 で、故障の行は増えない（SD29、NFR7.26、NFR12.14）")
  void neverFails(String name, String value) {
    long before = faults();

    HttpResponse<String> response = client.get(ORDERS + "?" + name + "=" + encode(value));

    assertThat(response.statusCode()).isIn(200, 404);
    assertThat(response.body()).contains("受注一覧").doesNotContain("<script>alert(1)</script>");
    assertThat(faults()).isEqualTo(before);
  }

  @Test
  @DisplayName("値がなければ、今日以降の 1 ページ目を示す（BR29.1、BR29.5）")
  void opensUpcomingWithoutValues() {
    HttpResponse<String> response = client.get(ORDERS);

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body()).containsPattern("今日以降に出荷する受注：[0-9]+ 件");
  }

  @ParameterizedTest(name = "scope={0}")
  @MethodSource("scopesOtherThanPast")
  @DisplayName("範囲は past のときだけ過去にし、ほかの値は今日以降にする（SD29、BR29.1）")
  void readsOnlyPastAsPast(String value) {
    assertThat(client.get(ORDERS + "?scope=" + encode(value)).body())
        .containsPattern("今日以降に出荷する受注：[0-9]+ 件");
  }

  static Stream<String> scopesOtherThanPast() {
    return Stream.of("", "PAST", "past ", "upcoming", "x".repeat(1_000));
  }

  @Test
  @DisplayName("範囲の past は、過去の一覧にする（BR29.1）")
  void readsPast() {
    assertThat(client.get(ORDERS + "?scope=past").body()).containsPattern("過去に出荷した受注：[0-9]+ 件");
  }

  @Test
  @DisplayName("10,000 文字の値は、アプリに届く前に受け取る側が断り、故障の行は増えない（SD29 の Q9）")
  void refusesHugeValue() {
    long before = faults();

    HttpResponse<String> response = client.get(ORDERS + "?order=" + "x".repeat(10_000));

    // 設計は 400 と書いたが、今の Tomcat は長すぎるアドレスを 414 で断る。アプリには届かない
    assertThat(response.statusCode()).isEqualTo(414);
    assertThat(faults()).isEqualTo(before);
  }

  @Test
  @DisplayName("S2 は読むだけで、POST は 405 で断る（SD31、NFR7.28）")
  void refusesPost() {
    assertThat(client.submit(ORDERS, ORDERS, "scope", "past").statusCode()).isEqualTo(405);
  }

  private static long faults() {
    return log().lines().filter(line -> line.contains("kind=fault")).count();
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }
}
