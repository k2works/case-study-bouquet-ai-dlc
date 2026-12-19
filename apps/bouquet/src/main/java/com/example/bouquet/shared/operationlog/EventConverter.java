package com.example.bouquet.shared.operationlog;

import ch.qos.logback.classic.pattern.ClassicConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxy;

/** 記録の 1 行の中身を作る。枠組みが書く記録は、届いた値を含むかもしれないので、文を除く（OD2）。 */
public final class EventConverter extends ClassicConverter {

  @Override
  public String convert(ILoggingEvent event) {
    if (event.getLoggerName().equals(OperationLog.LOGGER_NAME)) {
      return event.getFormattedMessage();
    }
    String fault =
        event.getThrowableProxy() instanceof ThrowableProxy proxy
            ? " " + FaultTrail.of(proxy.getThrowable())
            : "";
    return "kind=framework logger=" + event.getLoggerName() + fault;
  }
}
