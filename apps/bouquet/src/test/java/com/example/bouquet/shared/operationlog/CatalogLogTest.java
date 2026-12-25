package com.example.bouquet.shared.operationlog;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.slf4j.LoggerFactory;

@Tag("u3")
@Tag("u4")
@DisplayName("花材と花束の記録")
class CatalogLogTest {

  private static final String FIRST = "1a2b3c4d-0000-4000-8000-000000000001";
  private static final String SECOND = "1a2b3c4d-0000-4000-8000-000000000002";
  private static final String THIRD = "1a2b3c4d-0000-4000-8000-000000000003";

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

  static List<String> unreadableIds() {
    return UnreadableIds.ALL;
  }

  @Test
  @DisplayName("花束の登録、変更、削除は、操作の名前、花束の番号、写真の有無の 1 行（OD6）")
  void writesBouquetOperations() {
    log.doneForBouquet("registerBouquet", FIRST, true);
    log.doneForBouquet("removeBouquet", SECOND, false);

    assertThat(lines())
        .containsExactly(
            "op=registerBouquet kind=done bouquet=" + FIRST + " photo=yes",
            "op=removeBouquet kind=done bouquet=" + SECOND + " photo=no");
  }

  @Test
  @DisplayName("席を待ちきれないときは photoBusy、行を待ちきれないときは rowBusy の 1 行。行の待ちには花束の番号だけを添える（OD7）")
  void writesBusy() {
    log.busy("stagePhoto", OperationLog.Reason.PHOTO_BUSY);
    log.busyForBouquet("updateBouquet", OperationLog.Reason.ROW_BUSY, THIRD);

    assertThat(lines())
        .containsExactly(
            "op=stagePhoto kind=refused reason=photoBusy",
            "op=updateBouquet kind=refused reason=rowBusy bouquet=" + THIRD);
  }

  @Test
  @DisplayName("ほかの人が先に変えていた花束は、操作の名前と花束の番号の 1 行（OD6）")
  void writesConflict() {
    log.conflictForBouquet("updateBouquet", FIRST);

    assertThat(lines()).containsExactly("op=updateBouquet kind=conflict bouquet=" + FIRST);
  }

  @ParameterizedTest
  @MethodSource("unreadableIds")
  @DisplayName("スタッフの花束の記録も、決まった形に合わない花束の番号の代わりに unreadable だけを書く（SD28、Q6）")
  void hidesUnreadableBouquetIds(String sent) {
    log.conflictForBouquet("updateBouquet", sent);
    log.doneForBouquet("removeBouquet", sent, false);
    log.busyForBouquet("updateBouquet", OperationLog.Reason.ROW_BUSY, sent);

    assertThat(lines())
        .containsExactly(
            "op=updateBouquet kind=conflict bouquet=unreadable",
            "op=removeBouquet kind=done bouquet=unreadable photo=no",
            "op=updateBouquet kind=refused reason=rowBusy bouquet=unreadable");
  }

  @Test
  @DisplayName("花材と花束の書き方は、名前、説明、ファイルの名前を受け取る引数を持たない（SD21）")
  void cannotReceiveNamesOrDescriptions() {
    // 文字で受け取るのは、操作の名前と番号だけ
    assertThat(
            Arrays.stream(OperationLog.class.getMethods())
                .filter(method ->
                    method
                        .getName()
                        .matches("doneForBouquet|busy|busyForBouquet|conflictForBouquet"))
                .map(CatalogLogTest::signature))
        .containsExactlyInAnyOrder(
            "doneForBouquet(String,String,boolean)",
            "busy(String,Reason)",
            "busyForBouquet(String,Reason,String)",
            "conflictForBouquet(String,String)");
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
