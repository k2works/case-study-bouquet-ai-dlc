package com.example.bouquet.shared.operationlog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.lang.reflect.Method;
import java.util.Arrays;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

@Tag("u7")
@DisplayName("スタッフの入り口の記録")
class StaffAccessLogTest {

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
  @DisplayName("止めている名前、止め始め、入れ物の上限は注意、30 分の時間切れは情報の 1 行ずつ（OD14）")
  void writesStaffAccessLines() {
    log.suspendedLogin();
    log.suspensionStarted();
    log.failuresFull();
    log.sessionExpired();
    log.expiryEnded();

    assertThat(appender.list)
        .extracting(ILoggingEvent::getLevel, ILoggingEvent::getFormattedMessage)
        .containsExactly(
            tuple(Level.WARN, "op=login kind=suspended"),
            tuple(Level.WARN, "op=login kind=suspendedStarted"),
            tuple(Level.WARN, "op=login kind=failuresFull"),
            tuple(Level.INFO, "op=checkSession kind=expired"),
            tuple(Level.INFO, "op=checkExpiry kind=ended"));
  }

  @Test
  @DisplayName("U7 の書き方は引数を持たず、名前、印、名前の鍵の値を入れる場所がない（OD15）")
  void cannotReceiveNamesOrTokens() {
    assertThat(
            Arrays.stream(OperationLog.class.getMethods())
                .filter(method ->
                    method
                        .getName()
                        .matches(
                            "suspendedLogin|suspensionStarted|failuresFull|sessionExpired|expiryEnded")))
        .hasSize(5)
        .allMatch(method -> parameterCount(method) == 0);
  }

  private static int parameterCount(Method method) {
    return method.getParameterCount();
  }
}
