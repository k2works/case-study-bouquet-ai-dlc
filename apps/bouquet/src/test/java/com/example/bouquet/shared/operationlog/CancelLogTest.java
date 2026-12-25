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
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;

/** 取り消しの記録（BR47.1、OD20、OD22、SD54、NFR11.32、NFR11.34、NFR8.17）。受注番号と決まった値だけを書く。 */
@Tag("u9")
@DisplayName("取り消しの記録")
class CancelLogTest {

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

  @Test
  @DisplayName("取り消した行は、情報の重さで、操作の名前と受注番号だけ")
  void writesDone() {
    log.doneForCancel("cancelOrder", "A-0012");

    assertThat(lines()).containsExactly("op=cancelOrder kind=done order=A-0012");
    assertThat(appender.list).extracting(ILoggingEvent::getLevel).containsOnly(Level.INFO);
  }

  @Test
  @DisplayName("断った行は、情報の重さで、3 つの理由と受注番号。読めない番号は unreadable")
  void writesRefusals() {
    log.refusedForOrder("cancelOrder", OperationLog.CancelResult.ALREADY_CANCELLED, "A-0012");
    log.refusedForOrder("cancelOrder", OperationLog.CancelResult.TOO_LATE, "A-0012");
    log.refusedForOrder("cancelOrder", OperationLog.CancelResult.NOT_FOUND, "A-0012");
    log.refusedForOrder("cancelOrder", OperationLog.CancelResult.NOT_FOUND, "unreadable");

    assertThat(lines())
        .containsExactly(
            "op=cancelOrder kind=refused reason=alreadyCancelled order=A-0012",
            "op=cancelOrder kind=refused reason=tooLate order=A-0012",
            "op=cancelOrder kind=refused reason=notFound order=A-0012",
            "op=cancelOrder kind=refused reason=notFound order=unreadable");
    assertThat(appender.list).extracting(ILoggingEvent::getLevel).containsOnly(Level.INFO);
  }

  @Test
  @DisplayName("時間がかかった行は、注意の重さで、かかった時間のミリ秒、5 つの結果、受注番号")
  void writesSlow() {
    for (OperationLog.CancelResult result : OperationLog.CancelResult.values()) {
      log.slowForCancel("cancelOrder", Duration.ofMillis(10_000), result, "A-0012");
    }

    assertThat(lines())
        .containsExactly(
            "op=cancelOrder kind=slow elapsedMillis=10000 result=cancelled order=A-0012",
            "op=cancelOrder kind=slow elapsedMillis=10000 result=alreadyCancelled order=A-0012",
            "op=cancelOrder kind=slow elapsedMillis=10000 result=tooLate order=A-0012",
            "op=cancelOrder kind=slow elapsedMillis=10000 result=notFound order=A-0012",
            "op=cancelOrder kind=slow elapsedMillis=10000 result=fault order=A-0012");
    assertThat(appender.list).extracting(ILoggingEvent::getLevel).containsOnly(Level.WARN);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "A-12345678901234567890123456789012345678901234567890123456789012345678901234567890",
        "A-0012;",
        "A-0012\nop=fake",
        " A-0012",
        "A-0012 ",
        "B-1",
        "A-1000000000",
        "A-001",
        "見本 花子"
      })
  @DisplayName("受注番号は「A-」と 4 桁から 9 桁の数字のときだけそのまま書き、ほかは unreadable にして、入れた文字を出さない（SD54）")
  void hidesUnreadableOrderNumber(String sent) {
    log.doneForCancel("cancelOrder", sent);
    log.refusedForOrder("cancelOrder", OperationLog.CancelResult.TOO_LATE, sent);
    log.slowForCancel("cancelOrder", Duration.ofSeconds(11), OperationLog.CancelResult.FAULT, sent);

    assertThat(lines())
        .containsExactly(
            "op=cancelOrder kind=done order=unreadable",
            "op=cancelOrder kind=refused reason=tooLate order=unreadable",
            "op=cancelOrder kind=slow elapsedMillis=11000 result=fault order=unreadable");
    assertThat(LogValues.orderNumber(sent)).isEqualTo("unreadable");
  }

  @Test
  @DisplayName("200 文字の値と null も unreadable。4 桁と 9 桁の番号は、そのまま返す")
  void keepsReadableOrderNumber() {
    assertThat(LogValues.orderNumber("A-" + "1".repeat(198))).isEqualTo("unreadable");
    assertThat(LogValues.orderNumber(null)).isEqualTo("unreadable");
    assertThat(LogValues.orderNumber("A-0012")).isEqualTo("A-0012");
    assertThat(LogValues.orderNumber("A-123456789")).isEqualTo("A-123456789");
  }

  @Test
  @DisplayName("結果の種類は、cancelled、alreadyCancelled、tooLate、notFound、fault の 5 つ")
  void namesEveryResult() {
    assertThat(
            Arrays.stream(OperationLog.CancelResult.values()).map(OperationLog.CancelResult::label))
        .containsExactly("cancelled", "alreadyCancelled", "tooLate", "notFound", "fault");
  }

  @Test
  @DisplayName("取り消しの書き方は、欄の値を受け取る引数を持たない。文字で受け取るのは、操作の名前と受注番号だけ（SD54、NFR8.17）")
  void cannotReceiveFieldValues() {
    assertThat(
            Arrays.stream(OperationLog.class.getMethods())
                .filter(method ->
                    method.getName().matches("doneForCancel|refusedForOrder|slowForCancel"))
                .map(CancelLogTest::signature))
        .containsExactlyInAnyOrder(
            "doneForCancel(String,String)",
            "refusedForOrder(String,CancelResult,String)",
            "slowForCancel(String,Duration,CancelResult,String)");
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
