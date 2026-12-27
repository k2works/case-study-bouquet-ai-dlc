package bouquet.privacy.calculation;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 控えから戻す前の断り 6 つと、通す指定 3 つ（BR49.3、NFR9.19）。ファイルとデータベースを知らない。
 *
 * <p>断りは、重なったときもすべて並べる。通せるのは、決めた指定が決めた断りに対応するときだけ。通したときは、警告に残す。
 */
public final class RestoreGuards {
  /** 控えを戻してよい、控えを取った日からの日数の上限。 */
  public static final int MAX_AGE_DAYS = 31;

  /** 断り。並びは、判定と表示の順。 */
  public enum Refusal {
    BACKUP_UNUSABLE("控えが見つからないか、読めません。"),
    SCHEMA_TOO_NEW("控えの版が新しすぎます。今の版へ上げてから戻してください。"),
    LEDGER_UNREADABLE("求めの記録の保管場所を読めません。直してから戻してください。"),
    LEDGER_MISSING("求めの記録がありません。控えを取った後に受けた求めを、もう一度消せません。"),
    TOO_OLD("控えが古すぎます。" + MAX_AGE_DAYS + " 日より前の控えは、消した個人情報を戻してしまうおそれがあります。"),
    NO_SAFETY_COPY("戻す前の写しを取れません。");

    private final String text;

    Refusal(String text) {
      this.text = text;
    }

    public String text() {
      return text;
    }
  }

  /**
   * 戻す前に集めた様子。
   *
   * @param backupSchemaVersion 控えの表の変更の番号。分からなければ -1
   * @param ledgerMissing 求めの記録の置き場所そのものがない
   * @param corruptRequests 壊れた求めの数
   */
  public record Situation(
      boolean backupExists,
      boolean backupReadable,
      int backupSchemaVersion,
      int currentSchemaVersion,
      boolean ledgerReadable,
      boolean ledgerMissing,
      int corruptRequests,
      LocalDate backupCreatedOn,
      LocalDate today,
      boolean safetyCopyPossible,
      boolean hasManifest) {

    public Situation withBackupExists(boolean value) {
      return new Situation(
          value,
          backupReadable,
          backupSchemaVersion,
          currentSchemaVersion,
          ledgerReadable,
          ledgerMissing,
          corruptRequests,
          backupCreatedOn,
          today,
          safetyCopyPossible,
          hasManifest);
    }

    public Situation withBackupReadable(boolean value) {
      return new Situation(
          backupExists,
          value,
          backupSchemaVersion,
          currentSchemaVersion,
          ledgerReadable,
          ledgerMissing,
          corruptRequests,
          backupCreatedOn,
          today,
          safetyCopyPossible,
          hasManifest);
    }

    public Situation withBackupSchemaVersion(int value) {
      return new Situation(
          backupExists,
          backupReadable,
          value,
          currentSchemaVersion,
          ledgerReadable,
          ledgerMissing,
          corruptRequests,
          backupCreatedOn,
          today,
          safetyCopyPossible,
          hasManifest);
    }

    public Situation withLedgerReadable(boolean value) {
      return new Situation(
          backupExists,
          backupReadable,
          backupSchemaVersion,
          currentSchemaVersion,
          value,
          ledgerMissing,
          corruptRequests,
          backupCreatedOn,
          today,
          safetyCopyPossible,
          hasManifest);
    }

    public Situation withLedgerMissing(boolean value) {
      return new Situation(
          backupExists,
          backupReadable,
          backupSchemaVersion,
          currentSchemaVersion,
          ledgerReadable,
          value,
          corruptRequests,
          backupCreatedOn,
          today,
          safetyCopyPossible,
          hasManifest);
    }

    public Situation withCorruptRequests(int value) {
      return new Situation(
          backupExists,
          backupReadable,
          backupSchemaVersion,
          currentSchemaVersion,
          ledgerReadable,
          ledgerMissing,
          value,
          backupCreatedOn,
          today,
          safetyCopyPossible,
          hasManifest);
    }

    public Situation withBackupCreatedOn(LocalDate value) {
      return new Situation(
          backupExists,
          backupReadable,
          backupSchemaVersion,
          currentSchemaVersion,
          ledgerReadable,
          ledgerMissing,
          corruptRequests,
          value,
          today,
          safetyCopyPossible,
          hasManifest);
    }

    public Situation withSafetyCopyPossible(boolean value) {
      return new Situation(
          backupExists,
          backupReadable,
          backupSchemaVersion,
          currentSchemaVersion,
          ledgerReadable,
          ledgerMissing,
          corruptRequests,
          backupCreatedOn,
          today,
          value,
          hasManifest);
    }

    public Situation withHasManifest(boolean value) {
      return new Situation(
          backupExists,
          backupReadable,
          backupSchemaVersion,
          currentSchemaVersion,
          ledgerReadable,
          ledgerMissing,
          corruptRequests,
          backupCreatedOn,
          today,
          safetyCopyPossible,
          value);
    }
  }

  /**
   * 人が付ける指定。
   *
   * @param allowOldBackup 古すぎる控えを通す（{@code --allow-old-backup}）
   * @param withoutErasureRecords 求めの記録がないまま通す（{@code --without-erasure-records}）
   * @param skipSafetyCopy 戻す前の写しを省く（{@code --skip-safety-copy}）
   */
  public record Options(
      boolean allowOldBackup, boolean withoutErasureRecords, boolean skipSafetyCopy) {
    public static final Options NONE = new Options(false, false, false);
  }

  /**
   * 判定の結果。
   *
   * @param refusals 断り。空なら戻してよい
   * @param warnings 通した指定と、省いた確かめの警告
   * @param skipsCountChecks 件数の確かめを省く（一覧のない控え）
   */
  public record Verdict(List<Refusal> refusals, List<String> warnings, boolean skipsCountChecks) {
    public boolean mayProceed() {
      return refusals.isEmpty();
    }
  }

  private RestoreGuards() {}

  public static Verdict check(Situation situation, Options options) {
    var refusals = new ArrayList<Refusal>();
    var warnings = new ArrayList<String>();
    var usable = situation.backupExists() && situation.backupReadable();
    if (!usable) {
      refusals.add(Refusal.BACKUP_UNUSABLE);
    }
    if (usable && situation.backupSchemaVersion() > situation.currentSchemaVersion()) {
      refusals.add(Refusal.SCHEMA_TOO_NEW);
    }
    if (!situation.ledgerReadable() || situation.corruptRequests() > 0) {
      refusals.add(Refusal.LEDGER_UNREADABLE);
    }
    if (situation.ledgerMissing()) {
      if (options.withoutErasureRecords()) {
        warnings.add("--without-erasure-records を付けたため、求めの記録がないまま戻します。");
      } else {
        refusals.add(Refusal.LEDGER_MISSING);
      }
    }
    var oldest = situation.today().minusDays(MAX_AGE_DAYS);
    if (usable && situation.backupCreatedOn().isBefore(oldest)) {
      if (options.allowOldBackup()) {
        warnings.add("--allow-old-backup を付けたため、古い控えを戻します。");
      } else {
        refusals.add(Refusal.TOO_OLD);
      }
    }
    if (!situation.safetyCopyPossible()) {
      if (options.skipSafetyCopy()) {
        warnings.add("--skip-safety-copy を付けたため、戻す前の写しを取りません。");
      } else {
        refusals.add(Refusal.NO_SAFETY_COPY);
      }
    }
    var skipsCountChecks = !situation.hasManifest();
    if (skipsCountChecks) {
      warnings.add("控えに件数の一覧がないため、件数の確かめを省きます。");
    }
    return new Verdict(List.copyOf(refusals), List.copyOf(warnings), skipsCountChecks);
  }
}
