package bouquet.privacy;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 取り込みの結果。個人情報を含まない。
 *
 * @param succeeded 取り込みと表の変更が終わり、印が redoing になった
 * @param refusals 戻す前の断り（何も変えていない）。空でなければ戻していない
 * @param failure 取り込みなどが失敗したときの種類（restore-failed、migration-failed、counts など）。なければ空
 * @param warnings 通した指定と、省いた確かめの警告
 * @param safetyCopyName 戻す前の写しの名前。省いたときは null
 */
public record RestoreImportReport(
    boolean succeeded,
    List<String> refusals,
    String failure,
    List<String> warnings,
    String backupName,
    @Nullable String safetyCopyName) {}
