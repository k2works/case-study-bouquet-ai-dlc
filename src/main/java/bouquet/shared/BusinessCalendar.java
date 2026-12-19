package bouquet.shared;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;

/** 業務の日付（K1 の today）。日付を使う計算は、必ずこれを使う。 */
public class BusinessCalendar {
  /** 業務の日付を決める地域。PC の設定は使わない。 */
  public static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");

  private final Clock clock;
  private final LocalDate specifiedDate;

  /**
   * @param clock 本当の時刻を返す時計
   * @param specifiedDate 確かめのために指定した日付。空なら本当の日付を使う
   */
  public BusinessCalendar(Clock clock, String specifiedDate) {
    this.clock = clock;
    this.specifiedDate = specifiedDate.isBlank() ? null : parse(specifiedDate);
  }

  public LocalDate today() {
    return specifiedDate != null ? specifiedDate : LocalDate.ofInstant(clock.instant(), ZONE);
  }

  /** 確認用の日付を指定して起動したか。 */
  public boolean isSpecified() {
    return specifiedDate != null;
  }

  private static LocalDate parse(String value) {
    try {
      return LocalDate.parse(value);
    } catch (DateTimeException e) {
      throw new StartupException("BUSINESS_DATE の日付が正しくありません。2026-04-01 の形で指定してください。", e);
    }
  }
}
