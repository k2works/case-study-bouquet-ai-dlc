package bouquet.privacy.calculation;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 求めの記録（1 つの求めにつき 1 つのファイル）の行の書き方と読み方（BR47.1、NFR7.46）。ファイルを知らない。
 *
 * <p>行は、決めた項目だけを持つ。氏名、メールアドレス、注文番号は書かない。最後の行が壊れているだけなら、書き途中で止まった跡として捨てる。 途中の行が壊れているなら、自動では進めない。
 */
public final class LedgerLines {
  /** 1 つの求めが持てる行の数の上限（確かめ中、実行する、完了か行わなかった、に同じ行の書き足しを少し足す）。 */
  public static final int MAX_LINES = 4;

  private static final int VERSION = 1;
  private static final DateTimeFormatter MILLIS =
      DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);
  private static final Pattern ID = Pattern.compile("[0-9a-f]{32}");
  private static final Pattern REASON = Pattern.compile("[a-z][a-z-]{0,40}");
  private static final Pattern OBJECT =
      Pattern.compile(
          "\\{\"[a-z]+\":(\"[^\"\\\\]*\"|[0-9]+)(,\"[a-z]+\":(\"[^\"\\\\]*\"|[0-9]+))*\\}");
  private static final Pattern PAIR = Pattern.compile("\"([a-z]+)\":(\"([^\"\\\\]*)\"|([0-9]+))");
  private static final Set<String> KEYS =
      Set.of("v", "request", "customer", "progress", "on", "at", "finished", "reason");

  /** 読んだ結果の種類。 */
  public enum Kind {
    /** 行がない。 */
    EMPTY,
    /** 正常。最後の行が今の進み具合。 */
    NORMAL,
    /** 最後の行が書き途中だったので捨てた。 */
    TORN_TAIL_DROPPED,
    /** 壊れている。自動では進めない。 */
    CORRUPT
  }

  /**
   * 読んだ結果。
   *
   * @param progress 今の進み具合。有効な行がなければ null
   * @param validLines 使えた行の数
   */
  public record Reading(
      Kind kind,
      @Nullable ErasureProgress progress,
      @Nullable String requestId,
      @Nullable String customerId,
      @Nullable LocalDate on,
      @Nullable Instant finishedAt,
      @Nullable String reason,
      int validLines) {
    static Reading corrupt() {
      return new Reading(Kind.CORRUPT, null, null, null, null, null, null, 0);
    }
  }

  private record Parsed(
      ErasureProgress progress,
      String requestId,
      String customerId,
      LocalDate on,
      @Nullable Instant finishedAt,
      @Nullable String reason) {}

  private LedgerLines() {}

  /** 求めの記録に書き足す 1 行（改行は含まない）。 */
  public static String format(
      String requestId,
      String customerId,
      ErasureProgress progress,
      LocalDate on,
      Instant at,
      Optional<Instant> finished,
      Optional<String> reason) {
    var line = new StringBuilder(160);
    line.append("{\"v\":").append(VERSION);
    line.append(",\"request\":\"").append(requestId).append('"');
    line.append(",\"customer\":\"").append(customerId).append('"');
    line.append(",\"progress\":\"").append(progress.wireName()).append('"');
    line.append(",\"on\":\"").append(on).append('"');
    line.append(",\"at\":\"").append(MILLIS.format(at)).append('"');
    finished.ifPresent(
        value -> line.append(",\"finished\":\"").append(MILLIS.format(value)).append('"'));
    reason.ifPresent(value -> line.append(",\"reason\":\"").append(value).append('"'));
    return line.append('}').toString();
  }

  /**
   * 行から今の進み具合を読む。
   *
   * @param lines 改行で分けた行（空の行は含めない）
   * @param endsWithNewline ファイルの最後が改行で終わっているか
   */
  public static Reading read(List<String> lines, boolean endsWithNewline) {
    if (lines.isEmpty()) {
      return new Reading(Kind.EMPTY, null, null, null, null, null, null, 0);
    }
    if (lines.size() > MAX_LINES) {
      return Reading.corrupt();
    }
    var usable = new ArrayList<>(lines);
    var tornTail = false;
    var last = usable.getLast();
    if (!endsWithNewline || !OBJECT.matcher(last).matches()) {
      usable.removeLast();
      tornTail = true;
    }
    var parsed = new ArrayList<Parsed>();
    for (var line : usable) {
      var one = parse(line);
      if (one == null || !acceptable(parsed, one)) {
        return Reading.corrupt();
      }
      parsed.add(one);
    }
    var kind = tornTail ? Kind.TORN_TAIL_DROPPED : Kind.NORMAL;
    if (parsed.isEmpty()) {
      return new Reading(kind, null, null, null, null, null, null, 0);
    }
    var current = parsed.getLast();
    return new Reading(
        kind,
        current.progress(),
        current.requestId(),
        current.customerId(),
        current.on(),
        current.finishedAt(),
        current.reason(),
        parsed.size());
  }

  private static boolean acceptable(List<Parsed> before, Parsed next) {
    if (before.isEmpty()) {
      return next.progress() == ErasureProgress.CHECKING;
    }
    var first = before.getFirst();
    if (!first.requestId().equals(next.requestId())
        || !first.customerId().equals(next.customerId())) {
      return false;
    }
    var current = before.getLast().progress();
    return current == next.progress() || current.canMoveTo(next.progress());
  }

  /** 1 行を読む。形が決めたものと違えば null。 */
  private static @Nullable Parsed parse(String line) {
    if (!OBJECT.matcher(line).matches()) {
      return null;
    }
    var values = new HashMap<String, String>();
    var matcher = PAIR.matcher(line);
    while (matcher.find()) {
      var key = matcher.group(1);
      var value = matcher.group(3) != null ? matcher.group(3) : matcher.group(4);
      if (!KEYS.contains(key) || values.put(key, value) != null) {
        return null;
      }
    }
    return build(values);
  }

  private static @Nullable Parsed build(Map<String, String> values) {
    var progress = ErasureProgress.fromWire(values.get("progress")).orElse(null);
    var request = values.get("request");
    var customer = values.get("customer");
    var reason = values.get("reason");
    var valid =
        progress != null
            && String.valueOf(VERSION).equals(values.get("v"))
            && request != null
            && ID.matcher(request).matches()
            && customer != null
            && ID.matcher(customer).matches()
            && (reason == null || REASON.matcher(reason).matches())
            && values.containsKey("on")
            && values.containsKey("at");
    if (!valid) {
      return null;
    }
    try {
      var on = LocalDate.parse(values.get("on"));
      Instant.parse(values.get("at"));
      var finished = values.get("finished");
      return new Parsed(
          progress,
          request,
          customer,
          on,
          finished == null ? null : Instant.parse(finished),
          reason);
    } catch (DateTimeParseException e) {
      return null;
    }
  }
}
