package com.example.bouquet.shared.operationlog;

import java.sql.SQLException;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** 例外を、文を除いて書き表す。原因が重なっていれば、それぞれを同じ形で並べる（OD2）。 */
final class FaultTrail {

  private static final String OWN_PACKAGE = "com.example.bouquet.";
  private static final int MAX_CAUSES = 10;

  private FaultTrail() {}

  static String of(Throwable fault) {
    return Stream.iterate(fault, cause -> cause != null, Throwable::getCause)
        .limit(MAX_CAUSES)
        .map(FaultTrail::describe)
        .collect(Collectors.joining(" "));
  }

  private static String describe(Throwable cause) {
    String state = cause instanceof SQLException sql ? " state=" + sql.getSQLState() : "";
    return "cause=" + simpleName(cause.getClass().getName()) + state + place(cause);
  }

  /** 起きた場所。自分のコードの中で、いちばん近いところを選ぶ。 */
  private static String place(Throwable cause) {
    StackTraceElement[] trace = cause.getStackTrace();
    return Stream.of(trace)
        .filter(frame -> frame.getClassName().startsWith(OWN_PACKAGE))
        .findFirst()
        .or(() -> Stream.of(trace).findFirst())
        .map(frame ->
            " at="
                + simpleName(frame.getClassName())
                + "."
                + frame.getMethodName()
                + ":"
                + frame.getLineNumber())
        .orElse("");
  }

  private static String simpleName(String className) {
    String name = className.substring(className.lastIndexOf('.') + 1);
    return name.substring(name.lastIndexOf('$') + 1);
  }
}
