package bouquet.privacy;

import bouquet.accounts.Accounts;
import bouquet.shared.Actor;
import bouquet.shared.Result;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 個人情報の保護と、控えの、公開の入口（U8。BR52.2）。
 *
 * <p>画面に公開する入口は 4 つだけ。どれも最初に担当者であることを確かめ、確かめが通る前は、保存場所へ何も問い合わせない。得意先のログインの状態では全部断る。
 * そのほかの入口（止まった求めの続き、期限の消去）は、仕組みの側（1 日 1 回の処理、起動の追い付き、手元の命令）だけが使い、画面から呼ばない。
 */
@Component
public class PrivacyProtection {
  private static final ZoneId JAPAN = ZoneId.of("Asia/Tokyo");

  private final Accounts accounts;
  private final ErasureService erasure;
  private final Retention retention;
  private final Clock clock;

  private final RestoreRedo restoreRedo;
  private final RestoreImport restoreImport;
  private final DailyRunner dailyRunner;
  private final RestoreMarkerStore restoreMarkers;

  PrivacyProtection(
      Accounts accounts,
      ErasureService erasure,
      Retention retention,
      RestoreRedo restoreRedo,
      RestoreImport restoreImport,
      DailyRunner dailyRunner,
      RestoreMarkerStore restoreMarkers,
      Clock clock) {
    this.dailyRunner = dailyRunner;
    this.restoreMarkers = restoreMarkers;
    this.restoreRedo = restoreRedo;
    this.restoreImport = restoreImport;
    this.accounts = accounts;
    this.erasure = erasure;
    this.retention = retention;
    this.clock = clock;
  }

  // ---- 画面に公開する入口（担当者だけ） ----

  /** 「個人情報を消す」の小窓の中身（BR46.1）。読み取りだけ。 */
  public Result<ErasurePreview> previewErasure(Actor actor, String customerId) {
    return accounts.requireStaff(actor).then(staff -> erasure.preview(customerId));
  }

  /**
   * 個人情報を消す求めを受ける（BR46.2）。
   *
   * @param version 小窓を開いたときの得意先の版。違えば changed-by-other
   */
  public Result<ErasureOutcome> requestErasure(Actor actor, String customerId, int version) {
    return accounts.requireStaff(actor).then(staff -> erasure.erase(staff, customerId, version));
  }

  /** 途中で止まっている求め（S9 の上の枠）。得意先の番号と求めた日だけ。 */
  public Result<List<StalledErasureRow>> listStalledRequests(Actor actor) {
    return accounts.requireStaff(actor).then(staff -> Result.done(erasure.listStalled()));
  }

  /** 止まった求めの続き（S9 の「もう一度行う」）。版は比べない。 */
  public Result<ErasureOutcome> resumeErasureOfCustomer(Actor actor, String customerId) {
    return accounts.requireStaff(actor).then(staff -> erasure.resume(staff, customerId));
  }

  // ---- 仕組みの側だけが使う入口（画面から呼ばない） ----

  /** 止まっている求めを、古い順に 1 件ずつ続ける（起動の追い付き、1 日 1 回の処理）。 */
  public Resumption resumeStalledRequests() {
    return erasure.resumeStalled();
  }

  /**
   * 控えから戻した後の消し直しと確かめ（手元の命令 restore-redo と、起動のときの続きが呼ぶ）。何度行っても同じ。
   *
   * @return 結果。確かめがすべて成功したときだけ、休止を終えている
   */
  public RestoreReport redoAfterRestore() {
    return restoreRedo.run();
  }

  /**
   * 控えの取り込み（手元の命令 restore-import。持ち主の使い手だけ）。断りは何も変えない。
   *
   * @param owner 持ち主の使い手のつなぎ方
   */
  public RestoreImportReport restoreImport(
      String backupName,
      bouquet.privacy.calculation.RestoreGuards.Options options,
      bouquet.shared.database.DatabaseSettings owner) {
    return restoreImport.run(backupName, options, owner);
  }

  /**
   * 1 日 1 回の処理を、手で動かす（手元の命令 daily。段 1 は、最後に書いてから 2 分以上たった求めだけを続ける）。
   *
   * @return 全部の段が成功（または控えを飛ばした）なら done。失敗した段か、ほかの処理が動いているなら refused。どちらも段ごとの結果の文を持つ
   */
  public Result<String> runDaily() {
    var result = dailyRunner.run(true);
    if (result.skipped()) {
      return Result.refused("busy", "");
    }
    var text = new StringBuilder();
    for (var step : result.steps()) {
      text.append(step.name())
          .append(": ")
          .append(
              switch (step.outcome()) {
                case "succeeded" -> "成功";
                case "skipped" -> "飛ばした";
                default -> "失敗";
              })
          .append(step.count() > 0 ? "（" + step.count() + " 件）" : "")
          .append(step.hint().isEmpty() ? "" : "（" + step.hint() + "）")
          .append('\n');
    }
    return result.failed()
        ? Result.refused("daily-failed", text.toString())
        : Result.done(text.toString());
  }

  /**
   * 前の版に戻してよいかの確かめ（手元の命令 rollback-check）。戻す途中の印がある、または止まった求めがあれば、戻してはいけない。
   *
   * @return 戻してよければ done。戻してはいけなければ refused（理由の文を details に）
   */
  public Result<String> rollbackCheck() {
    var reasons = new java.util.ArrayList<String>();
    var marker = restoreMarkers.read();
    if (marker.unreadable() || marker.marker().isPresent()) {
      reasons.add("戻す途中の印があります。./bouquet restore --continue で戻す手順を終えてください。");
    }
    var stalled = erasure.listStalled().size();
    if (stalled > 0) {
      reasons.add("止まっている個人情報の消去が " + stalled + " 件あります。終わらせてから、前の版に戻してください。");
    }
    return reasons.isEmpty()
        ? Result.done("前の版に戻せます。\n")
        : Result.refused("rollback-blocked", String.join("\n", reasons));
  }

  /** 期限が過ぎた個人情報を、区切りごとに消す（1 日 1 回の処理、手元の命令）。 */
  public RetentionCounts runRetention() {
    return retention.run(LocalDate.ofInstant(clock.instant(), JAPAN));
  }
}
