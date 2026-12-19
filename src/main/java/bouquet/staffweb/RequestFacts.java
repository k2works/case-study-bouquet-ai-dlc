package bouquet.staffweb;

import bouquet.accounts.StaffIdentity;
import bouquet.shared.logging.OperationNumber;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;

/** 1 つの要求について、関門が決めて、後の部品と失敗の画面が使う値。 */
final class RequestFacts {
  /** 操作する担当者（StaffIdentity）。関門を通った要求にだけある。 */
  static final String IDENTITY = "bouquet.identity";

  private static final String NUMBER = "bouquet.requestNumber";
  private static final String LOCATION = "bouquet.location";
  private static final String REFUSAL = "bouquet.refusal";
  private static final String FAILURE = "bouquet.failure";

  private RequestFacts() {}

  /** 番号と場所を決める。外から渡された番号は使わない（NFR10.2）。 */
  static String begin(HttpServletRequest request) {
    var number = OperationNumber.create();
    request.setAttribute(NUMBER, number);
    var query = request.getQueryString();
    request.setAttribute(
        LOCATION, query == null ? request.getRequestURI() : request.getRequestURI() + "?" + query);
    return number;
  }

  static String numberOf(HttpServletRequest request) {
    return (String) request.getAttribute(NUMBER);
  }

  /** 初めに頼まれた場所。失敗の画面に移った後も変わらない。 */
  static String locationOf(HttpServletRequest request) {
    return (String) request.getAttribute(LOCATION);
  }

  static @Nullable StaffIdentity identityOf(HttpServletRequest request) {
    return (StaffIdentity) request.getAttribute(IDENTITY);
  }

  /** 断った理由の名前を、要求の記録のために残す。 */
  static void refuse(HttpServletRequest request, String reason) {
    request.setAttribute(REFUSAL, reason);
  }

  static @Nullable String refusalOf(HttpServletRequest request) {
    return (String) request.getAttribute(REFUSAL);
  }

  /** 仕組みの失敗を、要求の記録のために残す。 */
  static void fail(HttpServletRequest request, Throwable failure) {
    request.setAttribute(FAILURE, failure);
  }

  static @Nullable Throwable failureOf(HttpServletRequest request) {
    return (Throwable) request.getAttribute(FAILURE);
  }

  static boolean isReading(HttpServletRequest request) {
    return request.getMethod().equals("GET") || request.getMethod().equals("HEAD");
  }
}
