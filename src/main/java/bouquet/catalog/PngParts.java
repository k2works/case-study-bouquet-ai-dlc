package bouquet.catalog;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * PNG を、画像の読み手に渡す前に、かたまりごとに見分ける。
 *
 * <p>画素を表すのに要る 5 種類だけを残す。ほかは、中身を読まずに飛ばす。圧縮した大きな説明の文を、読み手に広げさせないためである。
 */
final class PngParts {
  private static final int SIGNATURE_BYTES = 8;
  private static final int HEADER_BYTES = 13;
  private static final Set<String> KEPT = Set.of("IHDR", "PLTE", "tRNS", "IDAT", "IEND");

  private PngParts() {}

  /** 読み通して、残すものだけにする。おかしければ UnreadablePhotoException か、読み過ぎの例外になる。 */
  static CheckedPhoto read(byte[] file) {
    var in = ByteBuffer.wrap(file).position(SIGNATURE_BYTES);
    if (in.getInt(SIGNATURE_BYTES) != HEADER_BYTES
        || !typeAt(file, SIGNATURE_BYTES).equals("IHDR")) {
      throw new UnreadablePhotoException("大きさの情報がありません。");
    }
    var width = in.getInt(16);
    var height = in.getInt(20);
    if (width <= 0 || height <= 0) {
      throw new UnreadablePhotoException("大きさがおかしい値です。");
    }
    var kept = new ByteArrayOutputStream();
    kept.write(file, 0, SIGNATURE_BYTES);
    var type = "";
    while (!type.equals("IEND")) {
      var start = in.position();
      var length = in.getInt();
      if (length < 0) {
        throw new UnreadablePhotoException("長さがおかしい値です。");
      }
      type = typeAt(file, start);
      // 長さ、種類、中身、誤りを見つける値。
      var end = Math.addExact(start + 12, length);
      in.position(end);
      if (KEPT.contains(type)) {
        kept.write(file, start, end - start);
      }
    }
    return new CheckedPhoto(
        PhotoFormat.PNG, width, height, ExifOrientation.NONE, 1, new PhotoFile(kept.toByteArray()));
  }

  private static String typeAt(byte[] file, int start) {
    return new String(file, start + 4, 4, StandardCharsets.ISO_8859_1);
  }
}
