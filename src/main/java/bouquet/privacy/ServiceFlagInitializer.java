package bouquet.privacy;

import bouquet.accounts.Accounts;
import bouquet.shared.ServiceFlag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

/**
 * 起動のときの、休止の旗の決め方（BR48.1、BR48.2）。画面を受け付ける前に、1 度だけ行う。
 *
 * <p>**印を先に、次に表**を読む。印が戻している途中（または読めない）なら、表を読まず、書かず、消し直しも行わず、旗だけを立てる。印が消し直している途中なら、
 * 旗を立て、休止を表に書き、消し直しを行う。印がなければ、表が休止のときだけ、休止のまま（印がない）にする。
 */
@Component
@org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
class ServiceFlagInitializer implements SmartInitializingSingleton {
  private static final Logger LOG = LoggerFactory.getLogger(ServiceFlagInitializer.class);

  private final RestoreMarkerStore markers;
  private final Accounts accounts;
  private final ServiceFlag flag;
  private final ObjectProvider<RestoreRedoer> redoer;

  @Autowired
  ServiceFlagInitializer(
      RestoreMarkerStore markers,
      Accounts accounts,
      ServiceFlag flag,
      ObjectProvider<RestoreRedoer> redoer) {
    this.markers = markers;
    this.accounts = accounts;
    this.flag = flag;
    this.redoer = redoer;
  }

  /** 試験と手順 26 のために、消し直しを直接渡せる形。 */
  ServiceFlagInitializer(
      RestoreMarkerStore markers, Accounts accounts, ServiceFlag flag, RestoreRedoer redoer) {
    this(markers, accounts, flag, new FixedProvider(redoer));
  }

  @Override
  public void afterSingletonsInstantiated() {
    initialize();
  }

  void initialize() {
    var reading = markers.read();
    if (reading.unreadable()) {
      flag.suspend(ServiceFlag.RESTORING);
      LOG.atError()
          .addKeyValue("event", "restore.marker-unreadable")
          .log("戻す途中の印を読めません。戻している途中として休止します。");
      return;
    }
    if (reading.marker().isPresent()) {
      var marker = reading.marker().get();
      if (RestoreMarker.RESTORING.equals(marker.stage())) {
        flag.suspend(ServiceFlag.RESTORING);
        LOG.atWarn()
            .addKeyValue("event", "restore.restoring-at-start")
            .log("戻している途中の印があります。休止します。");
        return;
      }
      flag.suspend(ServiceFlag.REDOING);
      redoAfterRestore();
      return;
    }
    try {
      if (accounts.getServiceState().isSuspended()) {
        flag.suspend(ServiceFlag.MARKER_MISSING);
        LOG.atError()
            .addKeyValue("event", "restore.marker-missing")
            .log("表は休止なのに、戻す途中の印がありません。休止のままにします。");
      }
    } catch (DataAccessException e) {
      LOG.atError()
          .addKeyValue("event", "service-state.unreadable")
          .setCause(e)
          .log("休止の表を読めませんでした。");
    }
  }

  private void redoAfterRestore() {
    try {
      var suspended = accounts.suspendService();
      if (!suspended.isDone()) {
        LOG.atError().addKeyValue("event", "restore.suspend-refused").log("休止を表に書けませんでした。");
      }
      var redo = redoer.getIfAvailable();
      if (redo == null) {
        LOG.atError()
            .addKeyValue("event", "restore.redo-unavailable")
            .log("消し直しの部品がありません。休止を続けます。");
        return;
      }
      redo.redo();
    } catch (RuntimeException e) {
      LOG.atError()
          .addKeyValue("event", "restore.redo-failed")
          .setCause(e)
          .log("戻した後の消し直しに失敗しました。休止を続けます。");
    }
  }

  /** 部品を 1 つだけ返す、固定の提供元。 */
  private record FixedProvider(RestoreRedoer value) implements ObjectProvider<RestoreRedoer> {
    @Override
    public RestoreRedoer getObject() {
      return value;
    }

    @Override
    public RestoreRedoer getObject(Object... args) {
      return value;
    }

    @Override
    public RestoreRedoer getIfAvailable() {
      return value;
    }

    @Override
    public RestoreRedoer getIfUnique() {
      return value;
    }
  }
}
