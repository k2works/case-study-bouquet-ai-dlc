package bouquet.privacy;

import bouquet.privacy.backup.LockProof;

/**
 * 1 日 1 回の処理の 6 つの段の中身（BR50.1）。段ごとに独立で、失敗は例外で伝える。件数は個人情報を含まない数だけ。
 *
 * <p>試験が段ごとに失敗させられるように、{@link DailyRunner} から分けてある。
 */
interface DailySteps {
  /** 段 1。止まった求めを古い順に続ける。手で動かすとき（manual）は、最後に書いてから 2 分以上たった求めだけ。 */
  int resumeRequests(boolean manual);

  /** 段 2。期限が過ぎた個人情報を消す。消した件数。 */
  int retention();

  /** 段 3。期限切れの下書き、ログインの状態、ログインの失敗の記録を消す。 */
  int purge();

  /** 段 4。控えを作る。ロックを持っている証拠を渡す。 */
  BackupStepResult backup(LockProof lock);

  /** 段 5。30 日たった控えを消す。 */
  int backupCleanup();

  /** 段 6。古い求めの記録を消す。 */
  int ledgerCleanup();

  /**
   * 控えの段の結果。
   *
   * @param outcome succeeded、skipped、failed
   * @param hint 失敗の手がかり（種類だけ）
   */
  record BackupStepResult(String outcome, String hint) {}
}
