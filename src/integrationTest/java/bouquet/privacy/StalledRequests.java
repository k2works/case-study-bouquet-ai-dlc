package bouquet.privacy;

import bouquet.privacy.calculation.ErasureProgress;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

/** 画面の試験のために、途中で止まった消す求めを、実コードの書き方（LedgerFiles、ErasureLedger）で作る。 */
public final class StalledRequests {
  private StalledRequests() {}

  /** 得意先の求めを、確かめの段まで書いて止める。ledger の置き場所は、アプリの設定と同じにする。 */
  public static String stallChecking(Path ledgerDirectory, String customerId, Instant at) {
    var files = new LedgerFiles(new DiskLedgerIo(), ledgerDirectory.toString());
    var ledger = new ErasureLedger(files);
    var requestId = ErasureLedger.newRequestId();
    ledger.write(
        requestId,
        customerId,
        ErasureProgress.CHECKING,
        LocalDate.ofInstant(at, java.time.ZoneId.of("Asia/Tokyo")),
        at,
        Optional.empty());
    return requestId;
  }
}
