package bouquet.shared;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** 日付、金額、日時の示し方（NFR15.2）。日時は日本時間で示す。 */
public final class JapaneseText {
  private static final DateTimeFormatter DATE =
      DateTimeFormatter.ofPattern("M月d日（E）", Locale.JAPANESE);
  private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("M/d");
  private static final DateTimeFormatter DATE_TIME =
      DateTimeFormatter.ofPattern("M月d日 H:mm").withZone(BusinessCalendar.ZONE);
  private static final DateTimeFormatter TIME =
      DateTimeFormatter.ofPattern("H:mm").withZone(BusinessCalendar.ZONE);

  private JapaneseText() {}

  /** 4月3日（金） */
  public static String date(LocalDate date) {
    return DATE.format(date);
  }

  /** 4/3。表の中だけで使う。 */
  public static String shortDate(LocalDate date) {
    return SHORT_DATE.format(date);
  }

  /** 2,500円 */
  public static String money(int yen) {
    return String.format(Locale.ROOT, "%,d円", yen);
  }

  /** 4月1日 9:15 */
  public static String dateTime(Instant instant) {
    return DATE_TIME.format(instant);
  }

  /** 今日のことなら 9:20、前の日のことなら 4月6日 9:20。 */
  public static String timeSeenAt(Instant instant, Instant now) {
    return dayOf(instant).equals(dayOf(now)) ? TIME.format(instant) : DATE_TIME.format(instant);
  }

  private static LocalDate dayOf(Instant instant) {
    return LocalDate.ofInstant(instant, BusinessCalendar.ZONE);
  }
}
