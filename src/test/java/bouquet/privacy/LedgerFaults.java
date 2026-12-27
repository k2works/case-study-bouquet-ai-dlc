package bouquet.privacy;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

/** 求めの記録への書き込みに、失敗を差し込む（テストの側だけ。製品には入れない）。 */
final class LedgerFaults implements LedgerIo {
  /** 何を失敗させるか。 */
  enum Fault {
    NONE,
    /** 書き出し（force）の失敗。 */
    FORCE,
    /** 満杯（書き込みの失敗）。 */
    FULL,
    /** 書いたと言って、実際には書かない（読み戻しで見つかる）。 */
    SILENT_LOSS,
    /** 書いている途中で止まる（半分だけ書く）。 */
    HALF_WRITE,
    /** ディレクトリの書き出しの失敗。 */
    DIRECTORY
  }

  private final LedgerIo real = new DiskLedgerIo();
  private final AtomicInteger skip = new AtomicInteger();
  private volatile Fault fault = Fault.NONE;

  /** 次の書き込みから、この失敗を起こす。 */
  void inject(Fault next) {
    fault = next;
  }

  /** 最初の count 回の書き込みは通し、その後で失敗させる。 */
  void injectAfter(int count, Fault next) {
    skip.set(count);
    fault = next;
  }

  void clear() {
    fault = Fault.NONE;
    skip.set(0);
  }

  private boolean active(Fault wanted) {
    if (fault != wanted) {
      return false;
    }
    return skip.getAndUpdate(value -> Math.max(0, value - 1)) <= 0;
  }

  @Override
  public int write(FileChannel channel, ByteBuffer data) throws IOException {
    if (fault == Fault.FULL && active(Fault.FULL)) {
      throw new IOException("No space left on device");
    }
    if (fault == Fault.SILENT_LOSS && active(Fault.SILENT_LOSS)) {
      var length = data.remaining();
      data.position(data.limit());
      return length;
    }
    if (fault == Fault.HALF_WRITE && active(Fault.HALF_WRITE)) {
      var half = data.remaining() / 2;
      var slice = data.slice(data.position(), half);
      real.write(channel, slice);
      data.position(data.position() + half);
      throw new IOException("interrupted in the middle");
    }
    return real.write(channel, data);
  }

  @Override
  public void force(FileChannel channel) throws IOException {
    if (fault == Fault.FORCE && active(Fault.FORCE)) {
      throw new IOException("force failed");
    }
    real.force(channel);
  }

  @Override
  public void forceDirectory(Path directory) throws IOException {
    if (fault == Fault.DIRECTORY && active(Fault.DIRECTORY)) {
      throw new IOException("directory force failed");
    }
    real.forceDirectory(directory);
  }

  /** テストの作業場所。プロジェクトの build/ の下に作り、システムの一時の場所を使わない。 */
  static Path scratch() throws IOException {
    var base = Path.of("build", "tmp", "ledger-tests");
    Files.createDirectories(base);
    return Files.createTempDirectory(base, "t");
  }
}
