package bouquet.shared;

import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * 休止の旗。仕組みの記憶の中の 1 つの値（BR48.1）。要求ごとの判定は、この読み取り 1 回だけで、保存場所に問い合わせない。
 *
 * <p>立てるのは、起動のときの決め方（印を先に、次に表）と、戻す手順だけ。理由は画面に出さず、状態の表示にだけ示す。
 */
@Component
public class ServiceFlag {
  /** 戻している途中。 */
  public static final String RESTORING = "restoring";

  /** 受けた求めを消し直している途中。 */
  public static final String REDOING = "redoing";

  /** 表は休止だが、印がない。休止のままにして警告する。 */
  public static final String MARKER_MISSING = "marker-missing";

  private static final String NONE = "";

  private final AtomicReference<String> reason = new AtomicReference<>(NONE);

  /** 休止にする。理由は restoring、redoing、marker-missing のどれか。 */
  public void suspend(String suspendedFor) {
    if (suspendedFor.isEmpty()) {
      throw new IllegalArgumentException("休止の理由が要ります。");
    }
    reason.set(suspendedFor);
  }

  /** 休止を終える。 */
  public void clear() {
    reason.set(NONE);
  }

  public boolean isSuspended() {
    return !reason.get().isEmpty();
  }

  /** 休止の理由。休止でなければ null。 */
  public @Nullable String reason() {
    var current = reason.get();
    return current.isEmpty() ? null : current;
  }
}
