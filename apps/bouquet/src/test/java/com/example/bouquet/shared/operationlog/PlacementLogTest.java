package com.example.bouquet.shared.operationlog;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.lang.reflect.Method;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;

@Tag("u4")
@DisplayName("確定の記録")
class PlacementLogTest {

  private static final String BOUQUET = "0f1e2d3c-4b5a-4968-8776-655443322110";

  private final OperationLog log = new OperationLog();
  private final Logger logger = (Logger) LoggerFactory.getLogger(OperationLog.LOGGER_NAME);
  private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

  @BeforeEach
  void listen() {
    appender.start();
    logger.addAppender(appender);
  }

  @AfterEach
  void stopListening() {
    logger.detachAppender(appender);
  }

  /** 花束の番号の決まった形に合わない値。 */
  static List<String> unreadableIds() {
    return UnreadableIds.ALL;
  }

  @Test
  @Tag("u8")
  @DisplayName("確定の断りは、情報の重さで、操作の名前、断りの種類、花束の番号、経路の 1 行（OD9、OD17、NFR11.19、BR42.1）")
  void writesRefusals() {
    log.refusedForBouquet("placeOrder", OperationLog.Refusal.QUOTE_CHANGED, BOUQUET, "web");
    log.refusedForBouquet("placeOrder", OperationLog.Refusal.NOT_ORDERABLE, BOUQUET, "phone");
    log.refusedForBouquet(
        "placeOrder", OperationLog.Refusal.DELIVERY_DATE_OUT_OF_RANGE, BOUQUET, "web");

    assertThat(lines())
        .containsExactly(
            "op=placeOrder kind=refused reason=quoteChanged bouquet=" + BOUQUET + " channel=web",
            "op=placeOrder kind=refused reason=notOrderable bouquet=" + BOUQUET + " channel=phone",
            "op=placeOrder kind=refused reason=deliveryDateOutOfRange bouquet="
                + BOUQUET
                + " channel=web");
    assertThat(appender.list).extracting(ILoggingEvent::getLevel).containsOnly(Level.INFO);
  }

  @ParameterizedTest
  @Tag("u8")
  @MethodSource("unreadableIds")
  @DisplayName("花束の番号が UUID の正規の形に合わなければ、値の代わりに unreadable を書き、入れた文字はどこにも出ない（OD9、SD28）")
  void hidesUnreadableBouquetId(String sent) {
    log.refusedForBouquet("placeOrder", OperationLog.Refusal.NOT_ORDERABLE, sent, "web");

    assertThat(lines())
        .containsExactly(
            "op=placeOrder kind=refused reason=notOrderable bouquet=unreadable channel=web");
    assertThat(LogValues.bouquetId(sent)).isEqualTo("unreadable");
  }

  @Test
  @DisplayName("値が届かなかったときも unreadable。正規の形の番号は、そのまま返す")
  void hidesMissingBouquetId() {
    assertThat(LogValues.bouquetId(null)).isEqualTo("unreadable");
    assertThat(LogValues.bouquetId(BOUQUET)).isEqualTo(BOUQUET);
  }

  @Test
  @Tag("u8")
  @DisplayName("時間がかかった確定は、注意の重さで、操作の名前、かかった時間のミリ秒、結果の種類、受注ができたときの受注番号、経路の 1 行（OD10、OD17、NFR11.20）")
  void writesSlowPlacement() {
    log.slowForOrder("placeOrder", Duration.ofMillis(10_432), "A-0007", "phone");
    log.slow("placeOrder", Duration.ofMillis(10_000), OperationLog.Outcome.QUOTE_CHANGED, "web");
    log.slow("placeOrder", Duration.ofSeconds(11), OperationLog.Outcome.FAULT, "phone");

    assertThat(lines())
        .containsExactly(
            "op=placeOrder kind=slow elapsedMillis=10432 result=placed order=A-0007 channel=phone",
            "op=placeOrder kind=slow elapsedMillis=10000 result=quoteChanged channel=web",
            "op=placeOrder kind=slow elapsedMillis=11000 result=fault channel=phone");
    assertThat(appender.list).extracting(ILoggingEvent::getLevel).containsOnly(Level.WARN);
  }

  @Test
  @DisplayName("結果の種類は、placed のほかに、確定の 4 つの断りと故障")
  void namesEveryOutcome() {
    assertThat(Arrays.stream(OperationLog.Outcome.values()).map(OperationLog.Outcome::label))
        .containsExactly(
            "invalidInput", "deliveryDateOutOfRange", "notOrderable", "quoteChanged", "fault");
  }

  @Test
  @Tag("u8")
  @DisplayName("受注ができた行には、送り直しの印と違ったことの印を、付くときだけ書き、最後に経路を書く（OD11、OD17、NFR11.21）")
  void marksResentOrders() {
    log.doneForOrder("placeOrder", "A-0001", false, false, "web");
    log.doneForOrder("placeOrder", "A-0001", true, false, "phone");
    log.doneForOrder("placeOrder", "A-0001", true, true, "phone");

    assertThat(lines())
        .containsExactly(
            "op=placeOrder kind=done order=A-0001 channel=web",
            "op=placeOrder kind=done order=A-0001 resent=true channel=phone",
            "op=placeOrder kind=done order=A-0001 resent=true differs=true channel=phone");
  }

  @Test
  @Tag("u8")
  @DisplayName("確定の書き方は、欄の値を受け取る引数を持たない。経路は文字で受け取り、記録の側で形を確かめる（SD28、Q2）")
  void cannotReceiveFieldValues() {
    // 文字で受け取るのは、操作の名前、花束の番号、受注番号、経路だけ
    assertThat(
            Arrays.stream(OperationLog.class.getMethods())
                .filter(method ->
                    method
                        .getName()
                        .matches(
                            "refusedForBouquet|slow|slowForOrder|doneForOrder|malformed|fault"))
                .map(PlacementLogTest::signature))
        .containsExactlyInAnyOrder(
            "refusedForBouquet(String,Refusal,String,String)",
            "slow(String,Duration,Outcome,String)",
            "slowForOrder(String,Duration,String,String)",
            "doneForOrder(String,String,boolean,boolean,String)",
            "malformed(String,List)",
            "malformed(String,List,String)",
            "fault(String,Throwable)",
            "fault(String,Throwable,String)");
  }

  @Test
  @Tag("u8")
  @DisplayName("確定の形の違う値の行は、欄の名前のあとに経路を書く（OD17、BR42.1）")
  void writesMalformedPlacementWithChannel() {
    log.malformed("placeOrder", List.of("submissionKey"), "phone");

    assertThat(lines())
        .containsExactly("op=placeOrder kind=malformed fields=submissionKey channel=phone");
    assertThat(appender.list).extracting(ILoggingEvent::getLevel).containsOnly(Level.WARN);
  }

  @Test
  @Tag("u8")
  @DisplayName("確定の故障の行は、誤りの重さで、故障の跡のあとに経路を書く（OD17、BR42.1）")
  void writesFaultWithChannel() {
    log.fault("placeOrder", new IllegalStateException("見本 花子"), "phone");

    assertThat(lines()).hasSize(1);
    assertThat(lines().getFirst())
        .matches("op=placeOrder kind=fault cause=IllegalStateException at=\\S+ channel=phone")
        .doesNotContain("見本");
    assertThat(appender.list).extracting(ILoggingEvent::getLevel).containsOnly(Level.ERROR);
  }

  @ParameterizedTest
  @Tag("u8")
  @ValueSource(
      strings = {
        "",
        "WEB",
        "web phone",
        "phone\nop=fake",
        "abcdefghijklmnopq",
        "web;",
        "電話",
        " web"
      })
  @DisplayName("経路は小文字の英字 1 から 16 文字のときだけそのまま書き、ほかは unreadable にして、入れた文字を出さない（Q2）")
  void hidesUnreadableChannel(String sent) {
    log.doneForOrder("placeOrder", "A-0001", false, false, sent);
    log.malformed("placeOrder", List.of("submissionKey"), sent);

    assertThat(lines())
        .containsExactly(
            "op=placeOrder kind=done order=A-0001 channel=unreadable",
            "op=placeOrder kind=malformed fields=submissionKey channel=unreadable");
    assertThat(LogValues.channel(sent)).isEqualTo("unreadable");
  }

  @Test
  @Tag("u8")
  @DisplayName("16 文字までの小文字の英字の経路はそのまま返し、null は unreadable（Q2）")
  void keepsReadableChannel() {
    assertThat(LogValues.channel("phone")).isEqualTo("phone");
    assertThat(LogValues.channel("abcdefghijklmnop")).isEqualTo("abcdefghijklmnop");
    assertThat(LogValues.channel(null)).isEqualTo("unreadable");
  }

  @Test
  @Tag("u8")
  @DisplayName("経路を受け取らない形の違う値と故障の行は、今の形のまま（確認、戻る操作、ほかの操作。OD17）")
  void keepsLinesWithoutChannel() {
    log.malformed("checkOrder", List.of("submissionKey"));
    log.fault("editOrder", new IllegalStateException());

    assertThat(lines().get(0)).isEqualTo("op=checkOrder kind=malformed fields=submissionKey");
    assertThat(lines().get(1))
        .matches("op=editOrder kind=fault cause=IllegalStateException at=\\S+")
        .doesNotContain("channel=");
  }

  private static String signature(Method method) {
    return method.getName()
        + "("
        + String.join(
            ",", Arrays.stream(method.getParameterTypes()).map(Class::getSimpleName).toList())
        + ")";
  }

  private List<String> lines() {
    return appender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
  }
}
