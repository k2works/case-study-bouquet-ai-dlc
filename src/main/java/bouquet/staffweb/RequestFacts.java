package bouquet.staffweb;

import bouquet.accounts.StaffIdentity;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;

/**
 * 社内の画面が使う、要求の事実。共通の部分は {@link bouquet.web.RequestFacts} が持ち、ここは社内だけの 操作する担当者（{@link
 * StaffIdentity}）を足して、同じ呼び方で渡す。
 */
final class RequestFacts {
  /** 操作する担当者（StaffIdentity）。関門を通った要求にだけある。共通の名札（ACTOR）とは別に持つ。 */
  static final String IDENTITY = "bouquet.identity";

  private RequestFacts() {}

  static String numberOf(HttpServletRequest request) {
    return bouquet.web.RequestFacts.numberOf(request);
  }

  static String locationOf(HttpServletRequest request) {
    return bouquet.web.RequestFacts.locationOf(request);
  }

  static @Nullable StaffIdentity identityOf(HttpServletRequest request) {
    return (StaffIdentity) request.getAttribute(IDENTITY);
  }

  static void refuse(HttpServletRequest request, String reason) {
    bouquet.web.RequestFacts.refuse(request, reason);
  }

  static void fail(HttpServletRequest request, Throwable failure) {
    bouquet.web.RequestFacts.fail(request, failure);
  }

  static boolean isReading(HttpServletRequest request) {
    return bouquet.web.RequestFacts.isReading(request);
  }
}
