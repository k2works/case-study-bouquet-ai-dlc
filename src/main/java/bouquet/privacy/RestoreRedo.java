package bouquet.privacy;

import bouquet.accounts.Accounts;
import bouquet.catalog.ProductPhotos;
import bouquet.ordering.Ordering;
import bouquet.shared.Actor;
import bouquet.shared.ServiceFlag;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 控えから戻した後の消し直しと確かめ（BR49.4、BR49.5、BR48.3。reliability-design.md の 8.5）。何度行っても同じ。
 *
 * <p>休止を始め、ログインの状態を終え、注文番号を進め、期限の消去を行い、求めの記録のすべての求めを古い順にもう一度行い、期限切れの入力を消す。 確かめ (b) から (e)
 * がすべて成功したときだけ、休止を終える。1 つでも失敗すれば、休止のまま、印は redoing のまま。
 */
@Component
class RestoreRedo implements RestoreRedoer {
  private static final Logger LOG = LoggerFactory.getLogger(RestoreRedo.class);
  private static final ZoneId JAPAN = ZoneId.of("Asia/Tokyo");
  private static final Actor ACTOR = Actor.system("restore-redo");

  private final RestoreMarkerStore markers;
  private final Accounts accounts;
  private final Ordering ordering;
  private final Retention retention;
  private final ErasureService erasure;
  private final ErasureStore store;
  private final RestoreChecks checks;
  private final ServiceFlag flag;
  private final Clock clock;
  private final ProductPhotos photos;

  RestoreRedo(
      ProductPhotos photos,
      RestoreMarkerStore markers,
      Accounts accounts,
      Ordering ordering,
      Retention retention,
      ErasureService erasure,
      ErasureStore store,
      RestoreChecks checks,
      ServiceFlag flag,
      Clock clock) {
    this.photos = photos;
    this.markers = markers;
    this.accounts = accounts;
    this.ordering = ordering;
    this.retention = retention;
    this.erasure = erasure;
    this.store = store;
    this.checks = checks;
    this.flag = flag;
    this.clock = clock;
  }

  @Override
  public void redo() {
    run();
  }

  RestoreReport run() {
    var reading = markers.read();
    if (reading.unreadable() || reading.marker().isEmpty()) {
      return failed("", null, List.of("marker"));
    }
    var marker = reading.marker().get();
    if (RestoreMarker.RESTORING.equals(marker.stage())) {
      // 取り込みが終わっていない。消し直しは行わない。
      return failed(marker.backupName(), marker.safetyCopyName(), List.of("restoring"));
    }
    var today = LocalDate.ofInstant(clock.instant(), JAPAN);

    // (1) 休止。すでに休止ならそのまま。
    flag.suspend(ServiceFlag.REDOING);
    accounts.suspendService();
    LOG.atWarn()
        .addKeyValue("event", "service.suspended")
        .addKeyValue("reason", "restore-redo")
        .log("戻した後の確かめのため、休止します。");
    // (2) ログインの状態をすべて終える。
    var sessions = accounts.endAllSessions();
    // (3) 注文番号を、戻す前の値より大きいところから始める。
    ordering.advanceOrderNumberTo(marker.orderNumberFloor());
    // (4) 期限の消去。
    retention.run(today);
    // (5) 求めの記録のすべての求めを、古い順にもう一度。
    var redone = erasure.redoAll();
    // (6) 期限切れの入力の途中、ログインの状態、ログインの失敗の記録を消す。
    store.purgeExpired();
    LOG.atInfo()
        .addKeyValue("event", "restore.step-completed")
        .addKeyValue("step", "redo")
        .addKeyValue("sessionsEnded", sessions)
        .addKeyValue("erased", redone.erased())
        .addKeyValue("failed", redone.failed())
        .log("戻した後の消し直しを行いました。");

    var failedChecks = new ArrayList<String>();
    if (redone.failed() > 0) {
      failedChecks.add("redo");
    }
    checks.counts(marker).ifPresent(hint -> failedChecks.add(note(RestoreChecks.COUNTS, hint)));
    checks
        .reconciled()
        .ifPresent(hint -> failedChecks.add(note(RestoreChecks.RECONCILIATION, hint)));
    checks
        .personalInfoGone(today)
        .ifPresent(hint -> failedChecks.add(note(RestoreChecks.PERSONAL_INFO, hint)));
    checks.noneChecking().ifPresent(hint -> failedChecks.add(note(RestoreChecks.CHECKING, hint)));
    if (!failedChecks.isEmpty()) {
      return failed(marker.backupName(), marker.safetyCopyName(), List.copyOf(failedChecks));
    }

    // (10) 表、印、旗の順に休止を終える。
    accounts.resumeService();
    store.recordRestored(ACTOR, "控えから戻した（消し直した得意先 " + redone.erased() + " 件）");
    markers.clear();
    flag.clear();
    LOG.atInfo().addKeyValue("event", "service.resumed").log("休止を終えました。");
    LOG.atInfo()
        .addKeyValue("event", "restore.completed")
        .addKeyValue("erased", redone.erased())
        .log("控えから戻しました。");
    // (f) 写真の不足は、警告だけで止めない。写真は控えに入らず、手で写してある。
    var warnings = new ArrayList<String>();
    var missing = photos.missingFileCount();
    if (missing > 0) {
      warnings.add("写真のファイルが " + missing + " 枚そろっていません。手で写してある写真を、写真の置き場所に戻してください。");
    }
    return new RestoreReport(
        true,
        List.of(),
        marker.backupName(),
        marker.safetyCopyName(),
        redone.erased(),
        List.copyOf(warnings));
  }

  private static String note(String check, String hint) {
    LOG.atError()
        .addKeyValue("event", "restore.failed")
        .addKeyValue("check", check)
        .log("戻した後の確かめに失敗しました。休止を続けます。");
    return check + ": " + hint;
  }

  private static RestoreReport failed(
      String backupName, String safetyCopyName, List<String> failedChecks) {
    return new RestoreReport(false, failedChecks, backupName, safetyCopyName, 0, List.of());
  }
}
