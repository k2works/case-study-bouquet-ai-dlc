package bouquet.privacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.privacy.LedgerFaults.Fault;
import bouquet.privacy.calculation.ErasureProgress;
import bouquet.privacy.calculation.LedgerLines;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("求めの記録のファイル（BR47.1、BR47.2、NFR7.45、NFR7.46、NFR2.31、NFR3.52）")
class LedgerFilesTest {
  private static final String CUSTOMER = "b71c0000000000000000000000000001";
  private static final LocalDate ON = LocalDate.of(2026, 12, 26);
  private static final Instant AT = Instant.parse("2026-12-26T02:00:01.123Z");

  private LedgerFaults faults;
  private LedgerFiles files;
  private ErasureLedger ledger;
  private String requestId;

  @BeforeEach
  void prepare() throws IOException {
    faults = new LedgerFaults();
    files = new LedgerFiles(faults, LedgerFaults.scratch().toString());
    ledger = new ErasureLedger(files);
    requestId = ErasureLedger.newRequestId();
  }

  private void write(ErasureProgress progress) {
    ledger.write(requestId, CUSTOMER, progress, ON, AT, Optional.empty());
  }

  private String text() throws IOException {
    return Files.readString(files.root().resolve("erasure").resolve(requestId + ".jsonl"));
  }

  @Test
  @DisplayName("進み具合を書くと、読み戻せる。ファイルは 0600、ディレクトリは 0700で、個人情報を持たない")
  void writesAndReadsBack() throws IOException {
    write(ErasureProgress.CHECKING);
    write(ErasureProgress.EXECUTING);
    ledger.write(requestId, CUSTOMER, ErasureProgress.COMPLETED, ON, AT, Optional.empty());

    var reading = ledger.read(requestId);

    assertThat(reading.progress()).isEqualTo(ErasureProgress.COMPLETED);
    assertThat(reading.validLines()).isEqualTo(3);
    assertThat(text()).doesNotContain("@", "O0", "name", "mail");
    var file = files.root().resolve("erasure").resolve(requestId + ".jsonl");
    assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(file)))
        .isEqualTo("rw-------");
    assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(files.root())))
        .isEqualTo("rwx------");
    assertThat(Files.size(file)).isLessThanOrEqualTo(LedgerFiles.MAX_FILE_BYTES);
  }

  @Test
  @DisplayName("同じ進み具合と、終わった後の書き足しは、何も書かず成功する（何度行っても同じ）")
  void appendIsIdempotent() throws IOException {
    write(ErasureProgress.CHECKING);
    write(ErasureProgress.CHECKING);
    ledger.write(requestId, CUSTOMER, ErasureProgress.DECLINED, ON, AT, Optional.of("unshipped"));
    ledger.write(requestId, CUSTOMER, ErasureProgress.DECLINED, ON, AT, Optional.of("unshipped"));
    write(ErasureProgress.EXECUTING);

    assertThat(text().lines().count()).isEqualTo(2);
    assertThat(ledger.read(requestId).progress()).isEqualTo(ErasureProgress.DECLINED);
    assertThat(ledger.read(requestId).reason()).isEqualTo("unshipped");
  }

  @Test
  @DisplayName("書き出し（force）の失敗では、書いていないものとして断り、元の長さに戻る。新しいファイルは残らない")
  void forceFailure() throws IOException {
    faults.inject(Fault.FORCE);

    assertThatThrownBy(() -> write(ErasureProgress.CHECKING))
        .isInstanceOf(LedgerWriteException.class);

    assertThat(ledger.read(requestId).kind()).isEqualTo(LedgerLines.Kind.EMPTY);
    assertThat(Files.exists(files.root().resolve("erasure").resolve(requestId + ".jsonl")))
        .isFalse();
    faults.clear();
    write(ErasureProgress.CHECKING);
    assertThat(ledger.read(requestId).progress()).isEqualTo(ErasureProgress.CHECKING);
  }

  @Test
  @DisplayName("追記の途中の失敗（満杯、半分だけ書いた）は、前の長さに戻り、前の進み具合のまま")
  void appendFailureKeepsThePreviousState() throws IOException {
    write(ErasureProgress.CHECKING);
    var before = text();
    faults.inject(Fault.FULL);
    assertThatThrownBy(() -> write(ErasureProgress.EXECUTING))
        .isInstanceOf(LedgerWriteException.class);
    faults.inject(Fault.HALF_WRITE);
    assertThatThrownBy(() -> write(ErasureProgress.EXECUTING))
        .isInstanceOf(LedgerWriteException.class);

    assertThat(text()).isEqualTo(before);
    assertThat(ledger.read(requestId).progress()).isEqualTo(ErasureProgress.CHECKING);
  }

  @Test
  @DisplayName("書いたと言って実際には書かれていない場合は、読み戻しで見つけて断る")
  void silentLossIsDetected() {
    faults.inject(Fault.SILENT_LOSS);

    assertThatThrownBy(() -> write(ErasureProgress.CHECKING))
        .isInstanceOf(LedgerWriteException.class);
  }

  @Test
  @DisplayName("ディレクトリの書き出しが失敗すれば、新しい求めは書けなかったものとして扱う")
  void directoryForceFailure() {
    faults.inject(Fault.DIRECTORY);

    assertThatThrownBy(() -> write(ErasureProgress.CHECKING))
        .isInstanceOf(LedgerWriteException.class);
  }

  @Test
  @DisplayName("前の書き込みが途中で止まった末尾（改行がない）は、次に書くとき切り詰められる")
  void tornTailIsTruncatedOnTheNextWrite() throws IOException {
    write(ErasureProgress.CHECKING);
    var file = files.root().resolve("erasure").resolve(requestId + ".jsonl");
    Files.writeString(file, "{\"v\":1,\"request\":\"3f9a", java.nio.file.StandardOpenOption.APPEND);

    assertThat(ledger.read(requestId).kind()).isEqualTo(LedgerLines.Kind.TORN_TAIL_DROPPED);
    assertThat(ledger.read(requestId).progress()).isEqualTo(ErasureProgress.CHECKING);
    write(ErasureProgress.EXECUTING);

    assertThat(ledger.read(requestId).kind()).isEqualTo(LedgerLines.Kind.NORMAL);
    assertThat(text().lines().count()).isEqualTo(2);
  }

  @Test
  @DisplayName("途中の行の壊れは、壊れた求めとして示し、書き足しを断る（自動では進めない）")
  void corruptRequestRefusesWrites() throws IOException {
    write(ErasureProgress.CHECKING);
    var file = files.root().resolve("erasure").resolve(requestId + ".jsonl");
    var good = Files.readString(file);
    Files.writeString(file, "garbage\n" + good);

    assertThat(ledger.read(requestId).kind()).isEqualTo(LedgerLines.Kind.CORRUPT);
    assertThatThrownBy(() -> write(ErasureProgress.EXECUTING))
        .isInstanceOf(LedgerWriteException.class);
  }

  @Test
  @DisplayName("得意先の番号から、終わっていない求めと最後の求めを引ける。終わった求めは終わっていない求めに数えない")
  void findsRequestsByCustomer() {
    write(ErasureProgress.CHECKING);
    var other = ErasureLedger.newRequestId();
    ledger.write(other, "a".repeat(32), ErasureProgress.CHECKING, ON, AT, Optional.empty());
    ledger.write(other, "a".repeat(32), ErasureProgress.DECLINED, ON, AT, Optional.of("unshipped"));

    assertThat(ledger.openRequestOf(CUSTOMER))
        .map(ErasureLedger.Request::requestId)
        .contains(requestId);
    assertThat(ledger.openRequestOf("a".repeat(32))).isEmpty();
    assertThat(ledger.latestRequestOf("a".repeat(32))).isPresent();
    assertThat(ledger.scan()).hasSize(2);
    assertThat(ledger.openRequestOf("0".repeat(32))).isEmpty();
  }

  @Test
  @DisplayName("求めの番号の形でないものは、ファイルの名前にしない")
  void refusesBadRequestIds() {
    assertThatThrownBy(() -> ledger.read("../etc/passwd"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("起動の確かめは、書けるなら true、書けなければ false で、起動は止めない")
  void probe() {
    assertThat(files.probe()).isTrue();
    assertThat(Files.exists(files.root().resolve(".probe"))).isFalse();
    faults.inject(Fault.FORCE);
    assertThat(files.probe()).isFalse();
  }

  // ---- 印と 1 日 1 回の処理の記録 ----

  @Test
  @DisplayName("印は、書いたとおりに読め、0600 で、一時のファイルを残さない。消せば、なくなる")
  void restoreMarkerRoundTrip() throws IOException {
    var store = new RestoreMarkerStore(files);
    var marker =
        new RestoreMarker(
            RestoreMarker.RESTORING,
            "a".repeat(32),
            1234,
            null,
            "bouquet-20261226-020000.dump",
            "--allow-old-backup",
            true,
            AT);

    assertThat(store.read().marker()).isEmpty();
    store.write(marker);
    store.write(marker.withStage(RestoreMarker.REDOING));

    var read = store.read();
    assertThat(read.unreadable()).isFalse();
    assertThat(read.marker()).contains(marker.withStage(RestoreMarker.REDOING));
    assertThat(
            PosixFilePermissions.toString(
                Files.getPosixFilePermissions(files.root().resolve("restore-marker.json"))))
        .isEqualTo("rw-------");
    assertThat(Files.exists(files.root().resolve("restore-marker.json.tmp"))).isFalse();
    store.clear();
    store.clear();
    assertThat(store.read().marker()).isEmpty();
  }

  @Test
  @DisplayName("印が読めない（壊れている、知らない状態）ときは、読めないと返す")
  void unreadableMarker() throws IOException {
    var store = new RestoreMarkerStore(files);
    files.ensureDirectories();
    var file = files.root().resolve("restore-marker.json");

    Files.writeString(file, "not json");
    assertThat(store.read().unreadable()).isTrue();
    Files.writeString(
        file, "{\"v\":1,\"stage\":\"weird\",\"restoreId\":\"" + "a".repeat(32) + "\"}");
    assertThat(store.read().unreadable()).isTrue();
    Files.writeString(
        file, "{\"v\":2,\"stage\":\"restoring\",\"restoreId\":\"" + "a".repeat(32) + "\"}");
    assertThat(store.read().unreadable()).isTrue();
  }

  @Test
  @DisplayName("印の書き出しが失敗すれば、前の印が残り、一時のファイルは残らない")
  void markerWriteFailureKeepsThePreviousMarker() throws IOException {
    var store = new RestoreMarkerStore(files);
    var first =
        new RestoreMarker(
            RestoreMarker.RESTORING, "b".repeat(32), 1, null, "x.dump", "", false, AT);
    store.write(first);
    faults.inject(Fault.FORCE);

    assertThatThrownBy(() -> store.write(first.withStage(RestoreMarker.REDOING)))
        .isInstanceOf(LedgerWriteException.class);

    assertThat(store.read().marker()).contains(first);
    assertThat(Files.exists(files.root().resolve("restore-marker.json.tmp"))).isFalse();
  }

  @Test
  @DisplayName("1 日 1 回の処理の記録は、上書きでき、書いたとおりに読める。ないか壊れていれば空")
  void dailyRunRecord() throws IOException {
    var store = new DailyRunStore(files);
    assertThat(store.read()).isEmpty();
    var running = new DailyRunStore.DailyRunRecord(AT, null, "running", 0, 0);
    var done = new DailyRunStore.DailyRunRecord(AT, AT.plusSeconds(5), "ok", 10, 3);

    store.write(running);
    assertThat(store.read()).contains(running);
    store.write(done);
    assertThat(store.read()).contains(done);
    Files.writeString(files.root().resolve("daily-run.json"), "[1,2]");
    assertThat(store.read()).isEmpty();
  }

  @Test
  @DisplayName("起動のとき、書きかけの *.tmp を消す")
  void deletesLeftovers() throws IOException {
    files.ensureDirectories();
    var leftover = files.root().resolve("restore-marker.json.tmp");
    Files.writeString(leftover, "half");

    files.deleteLeftovers();

    assertThat(Files.exists(leftover)).isFalse();
  }

  @Test
  @DisplayName("平らな JSON は、引用符とバックスラッシュを含む文字も書いたとおりに読め、形が違えば空")
  void flatJson() {
    var values = FlatJson.ordered();
    values.put("a", "x\"y\\z");
    values.put("n", 5);
    values.put("b", true);
    values.put("z", null);

    var read = FlatJson.read(FlatJson.write(values)).orElseThrow();

    assertThat(read)
        .containsEntry("a", "x\"y\\z")
        .containsEntry("n", "5")
        .containsEntry("b", "true");
    assertThat(read).doesNotContainKey("z");
    assertThat(FlatJson.read("{\"a\":1,\"a\":2}")).isEmpty();
    assertThat(FlatJson.read("{\"a\":[1]}")).isEmpty();
    assertThat(FlatJson.read("{}")).contains(java.util.Map.of());
  }
}
