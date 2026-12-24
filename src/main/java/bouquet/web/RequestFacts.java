package bouquet.web;

import bouquet.shared.logging.OperationNumber;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;

/** 1 つの要求について、関門が決めて、後の部品と失敗の画面が使う値。社内と得意先の入口が共通で使う。 */
public final class RequestFacts {
  /** 要求の記録に出す、操作する人の名札（{@link ActorLabel}）。関門を通った要求にだけある。 */
  public static final String ACTOR = "bouquet.actor";

  private static final String NUMBER = "bouquet.requestNumber";
  private static final String LOCATION = "bouquet.location";
  private static final String REFUSAL = "bouquet.refusal";
  private static final String FAILURE = "bouquet.failure";

  private RequestFacts() {}

  /** 番号と場所を決める。外から渡された番号は使わない（NFR10.2）。場所は、許可した問い合わせの項目だけを残す。 */
  public static String begin(HttpServletRequest request) {
    var number = OperationNumber.create();
    request.setAttribute(NUMBER, number);
    request.setAttribute(LOCATION, SafeLocation.of(request));
    return number;
  }

  public static String numberOf(HttpServletRequest request) {
    return (String) request.getAttribute(NUMBER);
  }

  /** 初めに頼まれた場所。失敗の画面に移った後も変わらない。 */
  public static String locationOf(HttpServletRequest request) {
    return (String) request.getAttribute(LOCATION);
  }

  public static @Nullable ActorLabel actorOf(HttpServletRequest request) {
    return (ActorLabel) request.getAttribute(ACTOR);
  }

  /** 断った理由の名前を、要求の記録のために残す。 */
  public static void refuse(HttpServletRequest request, String reason) {
    request.setAttribute(REFUSAL, reason);
  }

  public static @Nullable String refusalOf(HttpServletRequest request) {
    return (String) request.getAttribute(REFUSAL);
  }

  /** 仕組みの失敗を、要求の記録のために残す。 */
  public static void fail(HttpServletRequest request, Throwable failure) {
    request.setAttribute(FAILURE, failure);
  }

  public static @Nullable Throwable failureOf(HttpServletRequest request) {
    return (Throwable) request.getAttribute(FAILURE);
  }

  public static boolean isReading(HttpServletRequest request) {
    return request.getMethod().equals("GET") || request.getMethod().equals("HEAD");
  }
}
