package com.bouquet.tool;

import com.bouquet.shared.RefusalReason;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 操作が終わるたびに、ログへ 1 行を残します（NFR10.26）。
 *
 * <p>入れるのは、操作の名前、結果、断りの理由、番号だけです。実行した人の名前、パスワード、氏名、電話番号、住所、メッセージ、メールアドレスは、渡せません。日時と問い合わせ番号は、ログの設定が付けます。
 */
final class ToolLog {

  private static final Logger LOG = LoggerFactory.getLogger(ToolLog.class);

  private ToolLog() {}

  /** 成功を残します。 */
  static void succeeded(String operation, String detail) {
    write(operation, "SUCCESS", "-", detail);
  }

  /** 断りを残します。故障には数えません（NFR10.28）。 */
  static void refused(String operation, RefusalReason reason, String detail) {
    write(operation, "REFUSED", reason.name(), detail);
  }

  private static void write(String operation, String result, String reason, String detail) {
    LOG.info(
        "kind=tool operation={} result={} reason={}{}",
        operation,
        result,
        reason,
        detail.isEmpty() ? "" : " " + detail);
  }
}
