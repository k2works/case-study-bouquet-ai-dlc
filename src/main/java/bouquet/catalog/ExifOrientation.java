package bouquet.catalog;

import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Exif から、向きの番号だけを読む。
 *
 * <p>画像の読み手に付いた情報を読ませないために、自分で読む。おかしければ、向きがないものとする。
 */
final class ExifOrientation {
  static final int NONE = 1;

  private static final int TAG = 0x0112;
  private static final int SHORT = 3;
  private static final int ENTRY_BYTES = 12;
  private static final int LITTLE_ENDIAN = 0x4949;
  private static final int BIG_ENDIAN = 0x4D4D;

  private ExifOrientation() {}

  /**
   * 向きの番号（1 から 8）を返す。
   *
   * @param tiff Exif の、名前の後ろの部分
   */
  static int read(ByteBuffer tiff) {
    try {
      return find(tiff.slice());
    } catch (BufferUnderflowException | IllegalArgumentException _) {
      return NONE;
    }
  }

  private static int find(ByteBuffer tiff) {
    var order = Short.toUnsignedInt(tiff.getShort());
    if (order != LITTLE_ENDIAN && order != BIG_ENDIAN) {
      return NONE;
    }
    tiff.order(order == LITTLE_ENDIAN ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
    tiff.getShort();
    tiff.position(tiff.getInt());
    for (var rest = Short.toUnsignedInt(tiff.getShort()); rest > 0; rest--) {
      var entry = tiff.position();
      var tag = Short.toUnsignedInt(tiff.getShort());
      var type = Short.toUnsignedInt(tiff.getShort());
      tiff.getInt();
      var value = Short.toUnsignedInt(tiff.getShort());
      if (tag == TAG) {
        return type == SHORT && value >= 1 && value <= 8 ? value : NONE;
      }
      tiff.position(entry + ENTRY_BYTES);
    }
    return NONE;
  }
}
