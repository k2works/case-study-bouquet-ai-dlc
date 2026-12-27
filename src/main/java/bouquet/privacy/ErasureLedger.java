package bouquet.privacy;

import bouquet.privacy.calculation.ErasureProgress;
import bouquet.privacy.calculation.ErasureRules;
import bouquet.privacy.calculation.LedgerLines;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 個人情報を消す求めの記録（ledger/erasure/ の 1 求め 1 ファイル。BR47.1、BR47.2）。
 *
 * <p>書いた内容が残ってから次へ進む。氏名、メールアドレス、注文番号は書かない。1 つの求めの書き手は、同時に 1 つ。
 */
@Component
class ErasureLedger {
  private static final Logger LOG = LoggerFactory.getLogger(ErasureLedger.class);
  private static final SecureRandom RANDOM = new SecureRandom();

  /** 1 つの求めと、その今の読み取り。 */
  record Request(String requestId, LedgerLines.Reading reading) {}

  private final LedgerFiles files;

  ErasureLedger(LedgerFiles files) {
    this.files = files;
  }

  /** 無作為の求めの番号（32 桁の 16 進数）。 */
  static String newRequestId() {
    var bytes = new byte[16];
    RANDOM.nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }

  private Path fileOf(String requestId) {
    if (!ErasureRules.isRequestId(requestId)) {
      throw new IllegalArgumentException("求めの番号の形が正しくありません。");
    }
    return files.root().resolve("erasure").resolve(requestId + ".jsonl");
  }

  /**
   * 進み具合を 1 行足す。最後の行と同じ進み具合か、すでに終わった求めなら、何も書かず成功する（何度行っても同じ）。
   *
   * @throws LedgerWriteException 書けなかった、または求めが壊れている
   */
  void write(
      String requestId,
      String customerId,
      ErasureProgress progress,
      LocalDate on,
      Instant at,
      Optional<String> reason) {
    var file = fileOf(requestId);
    files.ensureDirectories();
    var current = read(requestId);
    if (current.kind() == LedgerLines.Kind.CORRUPT) {
      throw new LedgerWriteException("求めの記録が壊れています。", new IllegalStateException("corrupt-request"));
    }
    var last = current.progress();
    if (last != null && (last == progress || last.isFinished())) {
      return;
    }
    if (current.kind() == LedgerLines.Kind.TORN_TAIL_DROPPED) {
      LOG.atWarn()
          .addKeyValue("event", "ledger.torn-tail-dropped")
          .addKeyValue("requestId", requestId)
          .log("求めの記録の最後の行が壊れていたため、捨てました。");
    }
    var finished = progress.isFinished() ? Optional.of(at) : Optional.<Instant>empty();
    files.append(
        file, LedgerLines.format(requestId, customerId, progress, on, at, finished, reason));
  }

  /** 求めの今の読み取り。ファイルがなければ空の読み取り。 */
  LedgerLines.Reading read(String requestId) {
    var text = files.read(fileOf(requestId));
    if (text.isEmpty()) {
      return LedgerLines.read(List.of(), true);
    }
    return LedgerLines.read(text.get().lines(), text.get().endsWithNewline());
  }

  /** すべての求め。求めの番号の順。 */
  List<Request> scan() {
    var directory = files.root().resolve("erasure");
    var requests = new ArrayList<Request>();
    try (Stream<Path> children = Files.list(directory)) {
      for (var path : children.sorted().toList()) {
        var name = path.getFileName().toString();
        if (!name.endsWith(".jsonl")) {
          continue;
        }
        var id = name.substring(0, name.length() - ".jsonl".length());
        if (ErasureRules.isRequestId(id)) {
          requests.add(new Request(id, read(id)));
        }
      }
    } catch (java.nio.file.NoSuchFileException e) {
      return List.of();
    } catch (IOException e) {
      throw new LedgerWriteException("求めの記録を読めません。", e);
    }
    return List.copyOf(requests);
  }

  /** 求めのファイルを最後に書いてからの時間。読めなければ長い時間（続けてよい）とみなす。 */
  java.time.Duration sinceLastWrite(String requestId, Instant now) {
    try {
      var modified = Files.getLastModifiedTime(fileOf(requestId)).toInstant();
      return java.time.Duration.between(modified, now);
    } catch (java.io.IOException e) {
      return java.time.Duration.ofDays(1);
    }
  }

  /** 求めの記録を 1 つ消す（古い求めの掃除）。 */
  void delete(String requestId) {
    files.delete(fileOf(requestId));
  }

  /** 得意先の、終わっていない求め（確かめ中、実行する）。なければ空。 */
  Optional<Request> openRequestOf(String customerId) {
    return scan().stream()
        .filter(request -> customerId.equals(request.reading().customerId()))
        .filter(request ->
            request.reading().progress() != null && !request.reading().progress().isFinished())
        .findFirst();
  }

  /** 得意先の最後の求め。求めを書いた時刻の順で、いちばん新しいもの。 */
  Optional<Request> latestRequestOf(String customerId) {
    return scan().stream()
        .filter(request -> customerId.equals(request.reading().customerId()))
        .max(
            java.util.Comparator.comparing(
                    (Request request) -> request.reading().on(),
                    java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder()))
                .thenComparing(
                    request -> request.reading().finishedAt(),
                    java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder()))
                .thenComparing(Request::requestId));
  }
}
