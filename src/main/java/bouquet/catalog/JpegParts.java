package bouquet.catalog;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/**
 * JPEG を、画像の読み手に渡す前に、部分ごとに見分ける。
 *
 * <p>画素と色を表すのに要る部分だけを残し、付いた情報（Exif、説明の文、見本の画像など）を外す。広げる処理はしない。
 */
final class JpegParts {
  /** 読む回数の上限。ふつうの、少しずつ鮮明になる形は 10 回ほど。多すぎるものは、広げるのに時間がかかりすぎる。 */
  private static final int MAX_SCANS = 30;

  private static final int START_OF_SCAN = 0xDA;
  private static final int END_OF_IMAGE = 0xD9;

  /** 標準の印（JFIF）。色が YCbCr で書かれていることを、読み手に伝える。見本の画像は付けない。 */
  private static final byte[] JFIF = {
    (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0, 1, 1, 0, 0, 1, 0, 1, 0, 0
  };

  private final byte[] file;
  private final ByteBuffer in;
  private final ByteArrayOutputStream kept = new ByteArrayOutputStream();
  private int width;
  private int height;
  private int orientation = ExifOrientation.NONE;
  private int scans;
  private boolean hasJfif;
  private boolean hasExif;
  private boolean hasAdobe;

  private JpegParts(byte[] file) {
    this.file = file;
    this.in = ByteBuffer.wrap(file);
  }

  /** 読み通して、残すものだけにする。おかしければ UnreadablePhotoException か、読み過ぎの例外になる。 */
  static CheckedPhoto read(byte[] file) {
    return new JpegParts(file).read();
  }

  private CheckedPhoto read() {
    in.position(2);
    for (var marker = nextMarker(); marker != END_OF_IMAGE; marker = nextMarker()) {
      readSegment(marker);
    }
    if (width == 0 || height == 0 || scans == 0) {
      throw new UnreadablePhotoException("画素がありません。");
    }
    return new CheckedPhoto(PhotoFormat.JPEG, width, height, orientation, scans, pixels());
  }

  /** 次の印まで進む。間にあるものは捨てる。 */
  private int nextMarker() {
    var value = 0;
    while (value == 0) {
      while (nextByte() != 0xFF) {
        // 印の前にある、要らないものを飛ばす。
      }
      value = nextByte();
      while (value == 0xFF) {
        value = nextByte();
      }
    }
    return value;
  }

  private int nextByte() {
    return Byte.toUnsignedInt(in.get());
  }

  private void readSegment(int marker) {
    var start = in.position();
    var length = Short.toUnsignedInt(in.getShort());
    var content = in.slice(start + 2, length - 2);
    in.position(start + length);
    switch (marker) {
      // 大きさと書き方。
      case 0xC0, 0xC1, 0xC2, 0xC3, 0xC5, 0xC6, 0xC7, 0xC9, 0xCA, 0xCB, 0xCD, 0xCE, 0xCF -> {
        readSize(content);
        keep(marker, start, length);
      }
      // 画素を戻すための表と、区切り。
      case 0xC4, 0xCC, 0xDB, 0xDD -> keep(marker, start, length);
      case START_OF_SCAN -> {
        keep(marker, start, length);
        keepScan();
      }
      case 0xE0 -> hasJfif |= startsWith(content, "JFIF\0");
      case 0xE1 -> readExif(content);
      // 色の決まり（ICC）。
      case 0xE2 -> {
        if (startsWith(content, "ICC_PROFILE\0")) {
          keep(marker, start, length);
        }
      }
      // 色の書き方の印。12 バイトだけで、使う人の情報を含まない。
      case 0xEE -> {
        if (startsWith(content, "Adobe") && length == 14) {
          hasAdobe = true;
          keep(marker, start, length);
        }
      }
      case 0xE3, 0xE4, 0xE5, 0xE6, 0xE7, 0xE8, 0xE9, 0xEA, 0xEB, 0xEC, 0xED, 0xEF, 0xFE -> {
        // 付いた情報。残さない。
      }
      default -> throw new UnreadablePhotoException("知らない部分があります。");
    }
  }

  private void readSize(ByteBuffer content) {
    if (width != 0) {
      throw new UnreadablePhotoException("大きさが 2 つあります。");
    }
    height = Short.toUnsignedInt(content.getShort(1));
    width = Short.toUnsignedInt(content.getShort(3));
  }

  private void readExif(ByteBuffer content) {
    if (!hasExif && startsWith(content, "Exif\0")) {
      hasExif = true;
      if (content.limit() > 6) {
        orientation = ExifOrientation.read(content.position(6));
      }
    }
  }

  private void keep(int marker, int start, int length) {
    kept.write(0xFF);
    kept.write(marker);
    kept.write(file, start, length);
  }

  /** 画素の並びを、次の印の手前まで残す。 */
  private void keepScan() {
    scans++;
    if (scans > MAX_SCANS) {
      throw new UnreadablePhotoException("分けて書かれた回数が多すぎます。");
    }
    var start = in.position();
    while (true) {
      if (nextByte() == 0xFF) {
        var next = Byte.toUnsignedInt(in.get(in.position()));
        // 0 は画素の値の FF、D0 から D7 は途中の区切りで、どちらも続きがある。
        if (next != 0 && next != 0xFF && (next < 0xD0 || next > 0xD7)) {
          in.position(in.position() - 1);
          break;
        }
      }
    }
    kept.write(file, start, in.position() - start);
  }

  private PhotoFile pixels() {
    var bytes = new ByteArrayOutputStream(kept.size() + 22);
    bytes.write(0xFF);
    bytes.write(0xD8);
    if (hasJfif || (hasExif && !hasAdobe)) {
      bytes.writeBytes(JFIF);
    }
    bytes.writeBytes(kept.toByteArray());
    bytes.write(0xFF);
    bytes.write(END_OF_IMAGE);
    return new PhotoFile(bytes.toByteArray());
  }

  private static boolean startsWith(ByteBuffer content, String name) {
    var expected = name.getBytes(StandardCharsets.ISO_8859_1);
    return content.limit() >= expected.length
        && content.slice(0, expected.length).equals(ByteBuffer.wrap(expected));
  }
}
