package bouquet.purchasing.calculation;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 入荷の前の不足を、結果の画面へのクエリで運ぶ形と、前後の比べ（BR24.5、NFR1.23）。
 *
 * <p>サーバー側には何も残さない。1 組は「日付 8 桁:本数」で、90 組まで、クエリ全体は 4 KB まで。
 */
public final class ShortageQuery {
  /** クエリがない。 */
  public static final String MISSING = "missing";

  /** 形が外れている。 */
  public static final String INVALID = "invalid";

  /** クエリ全体の長さの上限。 */
  public static final int MAX_QUERY_LENGTH = 4_096;

  /** 組の数の上限。 */
  public static final int MAX_PAIRS = 90;

  private static final DateTimeFormatter DATE =
      DateTimeFormatter.ofPattern("uuuuMMdd").withResolverStyle(ResolverStyle.STRICT);
  private static final Pattern PAIR = Pattern.compile("([0-9]{8}):([0-9]{1,7})");

  private ShortageQuery() {}

  /**
   * 読んだ結果。
   *
   * @param reason 正しくないときの、missing か invalid。正しければ空
   */
  public record Parsed(boolean isValid, String reason, List<ShortageGap> gaps) {}

  /** 日付と本数の組を、コンマでつないだ文字にする。 */
  public static String encode(List<ShortageGap> gaps) {
    return gaps.stream()
        .map(gap -> DATE.format(gap.date()) + ":" + gap.quantity())
        .collect(Collectors.joining(","));
  }

  /**
   * クエリの値を確かめて読む。
   *
   * @param expectedItem 結果の画面の発注の単品コード
   * @param item クエリの単品コード。なければ null
   * @param pairs クエリの組。なければ null。空は「不足がなかった」
   * @param queryLength クエリ全体の長さ
   */
  public static Parsed parse(String expectedItem, String item, String pairs, int queryLength) {
    if (item == null || pairs == null) {
      return failed(MISSING);
    }
    if (queryLength > MAX_QUERY_LENGTH || !item.equals(expectedItem)) {
      return failed(INVALID);
    }
    if (pairs.isEmpty()) {
      return new Parsed(true, "", List.of());
    }
    var parts = pairs.split(",", -1);
    if (parts.length > MAX_PAIRS) {
      return failed(INVALID);
    }
    var gaps = new ArrayList<ShortageGap>();
    for (var part : parts) {
      var gap = gapOf(part);
      if (gap == null) {
        return failed(INVALID);
      }
      gaps.add(gap);
    }
    return new Parsed(true, "", List.copyOf(gaps));
  }

  private static ShortageGap gapOf(String part) {
    var matcher = PAIR.matcher(part);
    if (!matcher.matches()) {
      return null;
    }
    var quantity = Integer.parseInt(matcher.group(2));
    if (quantity < 1) {
      return null;
    }
    try {
      return new ShortageGap(LocalDate.parse(matcher.group(1), DATE), quantity);
    } catch (DateTimeParseException e) {
      return null;
    }
  }

  private static Parsed failed(String reason) {
    return new Parsed(false, reason, List.of());
  }

  /** 後にあって前になかった不足と、前より増えた不足の増えた分。もとからあった不足と減った不足は含めない。 */
  public static List<ShortageGap> newShortages(List<ShortageGap> before, List<ShortageGap> after) {
    Map<LocalDate, Integer> earlier = new HashMap<>();
    before.forEach(gap -> earlier.merge(gap.date(), gap.quantity(), Integer::sum));
    var increased = new ArrayList<ShortageGap>();
    for (var gap : after) {
      var grown = gap.quantity() - earlier.getOrDefault(gap.date(), 0);
      if (grown > 0) {
        increased.add(new ShortageGap(gap.date(), grown));
      }
    }
    return List.copyOf(increased);
  }
}
