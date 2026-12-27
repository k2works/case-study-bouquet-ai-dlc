package bouquet.privacy.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("求めの記録の行の読み取り（BR47.1、NFR7.46）")
class LedgerLinesTest {
  private static final String REQUEST = "3f9a0000000000000000000000000001";
  private static final String CUSTOMER = "b71c0000000000000000000000000001";
  private static final LocalDate ON = LocalDate.of(2026, 12, 26);
  private static final Instant AT = Instant.parse("2026-12-26T02:00:01.123Z");

  private static String line(ErasureProgress progress) {
    return LedgerLines.format(
        REQUEST, CUSTOMER, progress, ON, AT, Optional.empty(), Optional.empty());
  }

  private static String finished(ErasureProgress progress, String reason) {
    return LedgerLines.format(
        REQUEST, CUSTOMER, progress, ON, AT, Optional.of(AT), Optional.ofNullable(reason));
  }

  @Test
  @DisplayName("書く行は決めた形で、番号、進み具合、日付、時刻だけを持つ")
  void formatsTheDecidedShape() {
    assertThat(line(ErasureProgress.CHECKING))
        .isEqualTo(
            "{\"v\":1,\"request\":\""
                + REQUEST
                + "\",\"customer\":\""
                + CUSTOMER
                + "\",\"progress\":\"checking\",\"on\":\"2026-12-26\",\"at\":\"2026-12-26T02:00:01.123Z\"}");
    assertThat(finished(ErasureProgress.DECLINED, "unshipped"))
        .contains("\"finished\":\"2026-12-26T02:00:01.123Z\"", "\"reason\":\"unshipped\"");
    assertThat(line(ErasureProgress.CHECKING)).doesNotContain("name", "mail", "order");
  }

  @Test
  @DisplayName("正常な記録は、最後の行が今の進み具合")
  void readsANormalFile() {
    var lines =
        List.of(
            line(ErasureProgress.CHECKING),
            line(ErasureProgress.EXECUTING),
            finished(ErasureProgress.COMPLETED, null));

    var reading = LedgerLines.read(lines, true);

    assertThat(reading.kind()).isEqualTo(LedgerLines.Kind.NORMAL);
    assertThat(reading.progress()).isEqualTo(ErasureProgress.COMPLETED);
    assertThat(reading.requestId()).isEqualTo(REQUEST);
    assertThat(reading.customerId()).isEqualTo(CUSTOMER);
    assertThat(reading.on()).isEqualTo(ON);
    assertThat(reading.finishedAt()).isEqualTo(AT);
    assertThat(reading.validLines()).isEqualTo(3);
  }

  @Test
  @DisplayName("行われなかった求めは、理由と終えた時刻を持つ")
  void readsADeclinedRequest() {
    var reading =
        LedgerLines.read(
            List.of(
                line(ErasureProgress.CHECKING),
                finished(ErasureProgress.DECLINED, "suspend-timeout")),
            true);

    assertThat(reading.progress()).isEqualTo(ErasureProgress.DECLINED);
    assertThat(reading.reason()).isEqualTo("suspend-timeout");
  }

  @Test
  @DisplayName("最後の行が改行で終わらない、または読めないときは捨て、1 つ前の進み具合を今のものとする")
  void dropsATornLastLine() {
    var tornText = List.of(line(ErasureProgress.CHECKING), line(ErasureProgress.EXECUTING));
    var tornJson = List.of(line(ErasureProgress.CHECKING), "{\"v\":1,\"request\":\"3f9a");

    var withoutNewline = LedgerLines.read(tornText, false);
    var withBrokenJson = LedgerLines.read(tornJson, true);

    assertThat(withoutNewline.kind()).isEqualTo(LedgerLines.Kind.TORN_TAIL_DROPPED);
    assertThat(withoutNewline.progress()).isEqualTo(ErasureProgress.CHECKING);
    assertThat(withBrokenJson.kind()).isEqualTo(LedgerLines.Kind.TORN_TAIL_DROPPED);
    assertThat(withBrokenJson.progress()).isEqualTo(ErasureProgress.CHECKING);
  }

  @Test
  @DisplayName("1 行しかなく、その行が壊れているなら、進み具合なしで、捨てた印だけを返す。空のファイルは空")
  void onlyLineTornOrEmpty() {
    var torn = LedgerLines.read(List.of("{\"v\":"), false);
    var empty = LedgerLines.read(List.of(), true);

    assertThat(torn.kind()).isEqualTo(LedgerLines.Kind.TORN_TAIL_DROPPED);
    assertThat(torn.progress()).isNull();
    assertThat(empty.kind()).isEqualTo(LedgerLines.Kind.EMPTY);
  }

  @Test
  @DisplayName("途中の行が読めないときは、壊れている（自動では進めない）")
  void middleCorruptionStops() {
    var lines =
        List.of(
            line(ErasureProgress.CHECKING), "not json", finished(ErasureProgress.COMPLETED, null));

    assertThat(LedgerLines.read(lines, true).kind()).isEqualTo(LedgerLines.Kind.CORRUPT);
  }

  @Test
  @DisplayName("移りの誤り、始まりが確かめ中でない、知らない版、得意先や求めの食い違い、知らない項目は、壊れている")
  void otherCorruptions() {
    var badMove =
        List.of(line(ErasureProgress.CHECKING), finished(ErasureProgress.COMPLETED, null));
    var noStart = List.of(line(ErasureProgress.EXECUTING));
    var otherVersion = List.of(line(ErasureProgress.CHECKING).replace("\"v\":1", "\"v\":2"));
    var otherCustomer =
        List.of(
            line(ErasureProgress.CHECKING),
            line(ErasureProgress.EXECUTING).replace(CUSTOMER, "b71c0000000000000000000000000002"));
    var otherRequest =
        List.of(
            line(ErasureProgress.CHECKING),
            line(ErasureProgress.EXECUTING).replace(REQUEST, "3f9a0000000000000000000000000002"));
    var extraKey =
        List.of(
            line(ErasureProgress.CHECKING).replace("\"at\"", "\"email\":\"a@example.com\",\"at\""));
    var unknownProgress = List.of(line(ErasureProgress.CHECKING).replace("checking", "weird"));
    var badDate = List.of(line(ErasureProgress.CHECKING).replace("2026-12-26\"", "2026-13-40\""));
    var badId = List.of(line(ErasureProgress.CHECKING).replace(CUSTOMER, "NOT-HEX"));

    for (var corrupt :
        List.of(
            badMove,
            noStart,
            otherVersion,
            otherCustomer,
            otherRequest,
            extraKey,
            unknownProgress,
            badDate,
            badId)) {
      assertThat(LedgerLines.read(corrupt, true).kind()).isEqualTo(LedgerLines.Kind.CORRUPT);
    }
  }

  @Test
  @DisplayName("同じ進み具合の行が続いても壊れではない（冪等の書き足し）が、4 行を超えると壊れている")
  void repeatedAndTooLong() {
    var repeated = List.of(line(ErasureProgress.CHECKING), line(ErasureProgress.CHECKING));
    var tooLong =
        List.of(
            line(ErasureProgress.CHECKING),
            line(ErasureProgress.EXECUTING),
            finished(ErasureProgress.COMPLETED, null),
            finished(ErasureProgress.COMPLETED, null),
            finished(ErasureProgress.COMPLETED, null));

    assertThat(LedgerLines.read(repeated, true).kind()).isEqualTo(LedgerLines.Kind.NORMAL);
    assertThat(LedgerLines.read(tooLong, true).kind()).isEqualTo(LedgerLines.Kind.CORRUPT);
  }

  @Test
  @DisplayName("終わった求めの後に、さらに進む行があれば壊れている")
  void nothingAfterFinish() {
    var lines =
        List.of(
            line(ErasureProgress.CHECKING),
            finished(ErasureProgress.DECLINED, "unshipped"),
            line(ErasureProgress.EXECUTING));

    assertThat(LedgerLines.read(lines, true).kind()).isEqualTo(LedgerLines.Kind.CORRUPT);
  }
}
