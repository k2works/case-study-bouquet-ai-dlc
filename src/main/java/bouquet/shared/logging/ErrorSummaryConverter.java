package bouquet.shared.logging;

import ch.qos.logback.classic.pattern.ThrowableHandlingConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;

/** 画面（標準出力）に出す、エラーの手がかり。ファイルと同じ決まりで、例外の文を出さない。 */
public class ErrorSummaryConverter extends ThrowableHandlingConverter {

  @Override
  public String convert(ILoggingEvent event) {
    var summary = ErrorSummary.of(event);
    return summary == null ? "" : " [" + summary + "]";
  }
}
