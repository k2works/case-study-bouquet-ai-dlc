package bouquet.privacy;

import bouquet.privacy.calculation.ErasureProgress;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

/** 規模の試験のために、求めの記録を実コードの書き方（LedgerFiles、ErasureLedger）で count 件作る。 */
public final class LedgerScale {
  private LedgerScale() {}

  /**
   * 求めを count 件作る。open が true なら確かめ中で止め、false なら完了まで書く。
   *
   * @param first 得意先の番号を決める始めの数（番号は 32 桁の 16 進）
   */
  public static void write(Path ledgerDirectory, int first, int count, boolean open, Instant at) {
    var files = new LedgerFiles(new DiskLedgerIo(), ledgerDirectory.toString());
    var ledger = new ErasureLedger(files);
    var day = LocalDate.ofInstant(at, ZoneId.of("Asia/Tokyo"));
    for (var n = first; n < first + count; n++) {
      var customer = "%032x".formatted(0xE0000000L + n);
      var request = ErasureLedger.newRequestId();
      ledger.write(request, customer, ErasureProgress.CHECKING, day, at, Optional.empty());
      if (!open) {
        ledger.write(request, customer, ErasureProgress.EXECUTING, day, at, Optional.empty());
        ledger.write(request, customer, ErasureProgress.COMPLETED, day, at, Optional.empty());
      }
    }
  }
}
