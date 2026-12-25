package com.example.bouquet.shared.operationlog;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.slf4j.LoggerFactory;

/** 花材の番号を書く記録（OD18、BR42.2、NFR11.31）。 */
@Tag("u8")
@DisplayName("花材の番号の記録")
class MaterialLogTest {

  private static final String MATERIAL = "1a2b3c4d-5e6f-4a7b-8c9d-0e1f2a3b4c5d";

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

  /** UUID の正規の形に合わない値。 */
  static List<String> unreadableIds() {
    return UnreadableIds.ALL;
  }

  @Test
  @DisplayName("UUID の正規の形の花材の番号は、done、received、conflict でそのまま書く。在庫に足したかの印は今のまま")
  void writesReadableMaterialId() {
    log.done("saveStock", MATERIAL);
    log.received("receiveArrival", MATERIAL, true);
    log.received("receiveArrival", MATERIAL, false);
    log.conflict("saveStock", MATERIAL);

    assertThat(lines())
        .containsExactly(
            "op=saveStock kind=done material=" + MATERIAL,
            "op=receiveArrival kind=done material=" + MATERIAL + " stock=added",
            "op=receiveArrival kind=done material=" + MATERIAL + " stock=unchanged",
            "op=saveStock kind=conflict material=" + MATERIAL);
  }

  @ParameterizedTest
  @MethodSource("unreadableIds")
  @DisplayName("形の違う花材の番号は material=unreadable にし、入れた文字はどの行にも出ない（OD18）")
  void hidesUnreadableMaterialId(String sent) {
    log.done("saveStock", sent);
    log.received("receiveArrival", sent, true);
    log.conflict("saveStock", sent);

    assertThat(lines())
        .containsExactly(
            "op=saveStock kind=done material=unreadable",
            "op=receiveArrival kind=done material=unreadable stock=added",
            "op=saveStock kind=conflict material=unreadable");
  }

  @Test
  @DisplayName("値が届かなかったときも unreadable")
  void hidesMissingMaterialId() {
    log.done("saveStock", null);

    assertThat(lines()).containsExactly("op=saveStock kind=done material=unreadable");
  }

  private List<String> lines() {
    return appender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
  }
}
