package bouquet.privacy.calculation;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** 控えの名前の形と読み取り（BR49.1、NFR3.50）。ファイルを知らない。名前は、次の形だけを受け付ける。 */
public final class BackupNames {
  /** 名前の長さの上限。 */
  public static final int MAX_LENGTH = 128;

  /** 同じ秒に作る控えの通し番号の最大。 */
  public static final int MAX_SEQUENCE = 99;

  private static final ZoneId JAPAN = ZoneId.of("Asia/Tokyo");
  private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
  private static final Pattern VALID =
      Pattern.compile("bouquet-([0-9]{8})-[0-9]{6}(?:-[0-9]{1,2})?\\.dump");

  private BackupNames() {}

  /** 日本時間の日付と時刻で名前を作る。同じ秒の 2 つ目からは通し番号を付ける。 */
  public static String nameFor(Instant at, int sequence) {
    if (sequence < 0 || sequence > MAX_SEQUENCE) {
      throw new IllegalArgumentException("通し番号は 0 から " + MAX_SEQUENCE + " です。");
    }
    var stamp = STAMP.format(at.atZone(JAPAN));
    return "bouquet-" + stamp + (sequence == 0 ? "" : "-" + sequence) + ".dump";
  }

  /** 決めた形の名前か。パスの区切り、空白、改行、長すぎる名前を受け付けない。 */
  public static boolean isValid(@Nullable String name) {
    return name != null && name.length() <= MAX_LENGTH && VALID.matcher(name).matches();
  }

  /** 名前の日付（日本時間）。読めない名前は空。 */
  public static Optional<LocalDate> dateOf(@Nullable String name) {
    if (!isValid(name)) {
      return Optional.empty();
    }
    var matcher = VALID.matcher(name);
    if (!matcher.matches()) {
      return Optional.empty();
    }
    try {
      return Optional.of(LocalDate.parse(matcher.group(1), DateTimeFormatter.BASIC_ISO_DATE));
    } catch (DateTimeParseException e) {
      return Optional.empty();
    }
  }

  /** 控えの一覧（控えの名前に .json を足したもの）の名前。 */
  public static String manifestNameOf(String name) {
    return name + ".json";
  }

  /** 書きかけのときの名前。 */
  public static String partialNameOf(String name) {
    return name + ".partial";
  }

  /** 書きかけの名前か。 */
  public static boolean isPartial(@Nullable String name) {
    return name != null && (name.endsWith(".partial") || name.endsWith(".tmp"));
  }

  /** U8 より前に手で取った古い写しの名前か。仕組みは触らない。 */
  public static boolean isLegacyManual(@Nullable String name) {
    return name != null && name.startsWith("manual-");
  }
}
