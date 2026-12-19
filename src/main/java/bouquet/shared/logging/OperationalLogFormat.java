package bouquet.shared.logging;

import bouquet.shared.BusinessCalendar;
import ch.qos.logback.classic.spi.ILoggingEvent;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.json.JsonWriter;
import org.springframework.boot.logging.structured.StructuredLogFormatter;

/** 動作の記録のファイルの形（NFR10.1）。1 行に 1 件の JSON。 */
public class OperationalLogFormat implements StructuredLogFormatter<ILoggingEvent> {
  private static final DateTimeFormatter TIME =
      DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSxxx").withZone(BusinessCalendar.ZONE);

  private final JsonWriter<ILoggingEvent> writer =
      JsonWriter.<ILoggingEvent>of(
              members -> {
                members.add("time", event -> TIME.format(event.getInstant()));
                members.add("level", event -> event.getLevel().toString());
                members.addMapEntries(ILoggingEvent::getMDCPropertyMap);
                members.addMapEntries(OperationalLogFormat::valuesOf);
                members.add("message", ILoggingEvent::getFormattedMessage);
                members.add("logger", ILoggingEvent::getLoggerName);
                members
                    .add("error", ErrorSummary::of)
                    .whenNotNull()
                    .usingMembers(error -> {
                      error.add("type", ErrorSummary::type);
                      error.add("cause", ErrorSummary::cause).whenNotNull();
                      error.add("location", ErrorSummary::location).whenNotNull();
                      error.add("sqlState", ErrorSummary::sqlState).whenNotNull();
                      error.add("constraint", ErrorSummary::constraint).whenNotNull();
                      error.add("reason", ErrorSummary::reason).whenNotNull();
                    });
              })
          .withNewLineAtEnd();

  @Override
  public String format(ILoggingEvent event) {
    return writer.writeToString(event);
  }

  private static Map<String, @Nullable Object> valuesOf(ILoggingEvent event) {
    var values = new LinkedHashMap<String, @Nullable Object>();
    if (event.getKeyValuePairs() != null) {
      event.getKeyValuePairs().forEach(pair -> values.put(pair.key, pair.value));
    }
    return values;
  }
}
