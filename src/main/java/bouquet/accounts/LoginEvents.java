package bouquet.accounts;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * ログインの出来事を、動作の記録に残す（NFR10.5）。
 *
 * <p>まとまりの中で呼ばれたものは、確定した後に残す。元に戻された出来事は残さない。
 */
@Component
class LoginEvents {
  private static final Logger LOG = LoggerFactory.getLogger(LoginEvents.class);

  /** 間違えてパスワードが入れられることがあるため、登録のない ID の文字は残さない。 */
  private static final String UNKNOWN = "登録のない ID";

  /** ログインが終わった理由。 */
  enum End {
    LOGGED_OUT("ログアウト"),
    EXPIRED("期限"),
    STOPPED("使えない"),
    REISSUED("出し直し"),
    PASSWORD_DECIDED("パスワードの決め直し");

    private final String label;

    End(String label) {
      this.label = label;
    }
  }

  void succeeded(String staffId) {
    afterCommit(() ->
        LOG.atInfo()
            .addKeyValue("event", "login.succeeded")
            .addKeyValue("staffId", staffId)
            .log("ログインしました。"));
  }

  void failed(String staffId) {
    afterCommit(() ->
        LOG.atWarn()
            .addKeyValue("event", "login.failed")
            .addKeyValue("staffId", staffId)
            .log("ログインに失敗しました。"));
  }

  void failedByUnknown() {
    failed(UNKNOWN);
  }

  void locked(String staffId) {
    afterCommit(() ->
        LOG.atWarn()
            .addKeyValue("event", "login.locked")
            .addKeyValue("staffId", staffId)
            .log("続けて失敗したため、ログインを止めました。"));
  }

  /** 終わったログイン 1 つごとに 1 行を残す。 */
  void ended(String staffId, End reason, int count) {
    afterCommit(() -> {
      for (var i = 0; i < count; i++) {
        LOG.atInfo()
            .addKeyValue("event", "login.ended")
            .addKeyValue("staffId", staffId)
            .addKeyValue("reason", reason.label)
            .log("ログインが終わりました。");
      }
    });
  }

  private static void afterCommit(Runnable write) {
    if (!TransactionSynchronizationManager.isSynchronizationActive()) {
      write.run();
      return;
    }
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCommit() {
            write.run();
          }
        });
  }
}
