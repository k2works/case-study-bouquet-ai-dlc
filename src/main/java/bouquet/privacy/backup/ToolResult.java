package bouquet.privacy.backup;

/**
 * 外の命令の結果。
 *
 * @param exitCode 終了番号。上限で止めたときは -1
 * @param stderr 標準エラーの先頭（4 KB まで）
 * @param timedOut 上限で止めたか
 */
public record ToolResult(int exitCode, String stderr, boolean timedOut) {
  public boolean succeeded() {
    return !timedOut && exitCode == 0;
  }
}
