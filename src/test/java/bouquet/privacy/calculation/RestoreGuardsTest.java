package bouquet.privacy.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.privacy.calculation.RestoreGuards.Options;
import bouquet.privacy.calculation.RestoreGuards.Refusal;
import bouquet.privacy.calculation.RestoreGuards.Situation;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("戻す前の断り 6 つと、通す指定 3 つ（BR49.3、NFR9.19）")
class RestoreGuardsTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 26);

  private static Situation fine() {
    return new Situation(true, true, 8, 8, true, false, 0, TODAY.minusDays(1), TODAY, true, true);
  }

  private static RestoreGuards.Verdict check(Situation situation) {
    return RestoreGuards.check(situation, Options.NONE);
  }

  @Test
  @DisplayName("何も問題がなければ断らず、警告もない")
  void passes() {
    var verdict = check(fine());

    assertThat(verdict.refusals()).isEmpty();
    assertThat(verdict.warnings()).isEmpty();
    assertThat(verdict.mayProceed()).isTrue();
  }

  @Test
  @DisplayName("控えがない、読めない、検査用の値が合わない。指定では通せない")
  void unusableBackup() {
    var verdict =
        RestoreGuards.check(fine().withBackupReadable(false), new Options(true, true, true));

    assertThat(verdict.refusals()).containsExactly(Refusal.BACKUP_UNUSABLE);
    assertThat(RestoreGuards.check(fine().withBackupExists(false), Options.NONE).refusals())
        .containsExactly(Refusal.BACKUP_UNUSABLE);
  }

  @Test
  @DisplayName("控えの表の変更の番号が今の版より新しいと、断る。同じ番号は通す")
  void schemaTooNew() {
    assertThat(check(fine().withBackupSchemaVersion(9)).refusals())
        .containsExactly(Refusal.SCHEMA_TOO_NEW);
    assertThat(check(fine().withBackupSchemaVersion(7)).refusals()).isEmpty();
    assertThat(
            RestoreGuards.check(fine().withBackupSchemaVersion(9), new Options(true, true, true))
                .refusals())
        .containsExactly(Refusal.SCHEMA_TOO_NEW);
  }

  @Test
  @DisplayName("求めの記録の保管場所が読めない、壊れた求めがある。--without-erasure-records でも通せない")
  void ledgerUnreadable() {
    var unreadable = fine().withLedgerReadable(false);
    var corrupt = fine().withCorruptRequests(1);

    assertThat(RestoreGuards.check(unreadable, new Options(true, true, true)).refusals())
        .containsExactly(Refusal.LEDGER_UNREADABLE);
    assertThat(RestoreGuards.check(corrupt, new Options(true, true, true)).refusals())
        .containsExactly(Refusal.LEDGER_UNREADABLE);
  }

  @Test
  @DisplayName("求めの記録がないときは断る。--without-erasure-records だけが通し、警告に残す")
  void ledgerMissing() {
    var missing = fine().withLedgerMissing(true);

    assertThat(check(missing).refusals()).containsExactly(Refusal.LEDGER_MISSING);
    var allowed = RestoreGuards.check(missing, new Options(false, true, false));
    assertThat(allowed.refusals()).isEmpty();
    assertThat(allowed.mayProceed()).isTrue();
    assertThat(allowed.warnings()).anyMatch(text -> text.contains("--without-erasure-records"));
    assertThat(RestoreGuards.check(missing, new Options(true, false, true)).refusals())
        .containsExactly(Refusal.LEDGER_MISSING);
  }

  @Test
  @DisplayName("控えを取った日が今日から 31 日より前なら断る。31 日ちょうどは通す。--allow-old-backup だけが通す")
  void tooOld() {
    var thirtyOne = fine().withBackupCreatedOn(TODAY.minusDays(31));
    var thirtyTwo = fine().withBackupCreatedOn(TODAY.minusDays(32));

    assertThat(check(thirtyOne).refusals()).isEmpty();
    assertThat(check(thirtyTwo).refusals()).containsExactly(Refusal.TOO_OLD);
    var allowed = RestoreGuards.check(thirtyTwo, new Options(true, false, false));
    assertThat(allowed.refusals()).isEmpty();
    assertThat(allowed.warnings()).anyMatch(text -> text.contains("--allow-old-backup"));
    assertThat(RestoreGuards.check(thirtyTwo, new Options(false, true, true)).refusals())
        .containsExactly(Refusal.TOO_OLD);
  }

  @Test
  @DisplayName("戻す前の写しを取れないときは断る。--skip-safety-copy だけが通す")
  void noSafetyCopy() {
    var cannot = fine().withSafetyCopyPossible(false);

    assertThat(check(cannot).refusals()).containsExactly(Refusal.NO_SAFETY_COPY);
    var allowed = RestoreGuards.check(cannot, new Options(false, false, true));
    assertThat(allowed.refusals()).isEmpty();
    assertThat(allowed.warnings()).anyMatch(text -> text.contains("--skip-safety-copy"));
  }

  @Test
  @DisplayName("一覧がない控えは、件数の確かめを省いて警告する。断りではない")
  void legacyBackupWithoutManifest() {
    var verdict = check(fine().withHasManifest(false).withBackupSchemaVersion(-1));

    assertThat(verdict.refusals()).isEmpty();
    assertThat(verdict.warnings()).anyMatch(text -> text.contains("一覧がない"));
    assertThat(verdict.skipsCountChecks()).isTrue();
    assertThat(check(fine()).skipsCountChecks()).isFalse();
  }

  @Test
  @DisplayName("断りが重なったときは、すべて並べる。文言は規則の文のとおり")
  void listsEveryRefusalWithTheDecidedText() {
    var verdict =
        check(
            fine()
                .withBackupCreatedOn(TODAY.minusDays(40))
                .withSafetyCopyPossible(false)
                .withLedgerMissing(true));

    assertThat(verdict.refusals())
        .containsExactlyInAnyOrder(Refusal.TOO_OLD, Refusal.NO_SAFETY_COPY, Refusal.LEDGER_MISSING);
    assertThat(verdict.mayProceed()).isFalse();
    assertThat(Refusal.LEDGER_MISSING.text()).isEqualTo("求めの記録がありません。控えを取った後に受けた求めを、もう一度消せません。");
    assertThat(Refusal.TOO_OLD.text()).startsWith("控えが古すぎます");
    assertThat(Refusal.NO_SAFETY_COPY.text()).startsWith("戻す前の写しを取れません");
    assertThat(Refusal.SCHEMA_TOO_NEW.text()).startsWith("控えの版が新しすぎます");
    assertThat(Refusal.BACKUP_UNUSABLE.text()).startsWith("控えが見つからないか");
    assertThat(Refusal.LEDGER_UNREADABLE.text()).startsWith("求めの記録の保管場所を読めません");
    assertThat(Refusal.values()).hasSize(6);
  }
}
