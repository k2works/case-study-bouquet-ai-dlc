package bouquet.privacy;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Path;

/**
 * 求めの記録を書くときの、保存場所への 3 つの働き。書き込み、書き出し（fsync）、親ディレクトリの書き出し。
 *
 * <p>ここだけを置き換えれば、書き出しの失敗や満杯を差し込める。テストの側が、この部品を包む（製品には差し込みの部品を入れない）。
 */
interface LedgerIo {
  /** 1 回の書き込み。書けた長さを返す。 */
  int write(FileChannel channel, ByteBuffer data) throws IOException;

  /** ファイルの内容と属性を、保存場所まで書き出す。 */
  void force(FileChannel channel) throws IOException;

  /** ディレクトリの記録（新しいファイルの名前、名前の替え）を書き出す。 */
  void forceDirectory(Path directory) throws IOException;
}
