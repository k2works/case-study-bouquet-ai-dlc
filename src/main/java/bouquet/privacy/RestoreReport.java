package bouquet.privacy;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 戻した後の消し直しと確かめの結果。手元の命令の最後の出力に使う。個人情報を含まない。
 *
 * @param succeeded 確かめがすべて成功し、休止を終えたか
 * @param failedChecks 失敗した確かめの名前（b から e）。成功なら空
 * @param backupName 戻した控えの名前
 * @param safetyCopyName 戻す前の写しの名前。取らなかったときは null
 * @param erasedAgain 消し直した得意先の数
 * @param warnings 警告（止めない）
 */
public record RestoreReport(
    boolean succeeded,
    List<String> failedChecks,
    String backupName,
    @Nullable String safetyCopyName,
    int erasedAgain,
    List<String> warnings) {}
