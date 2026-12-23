package bouquet.testing;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/** テストの中で作る写真。本物の写真は使わない。付いた情報は、どれも作り物の値とする。 */
public final class Pictures {
  /** 付いた情報に入れる印。保存したファイルに残っていないことを確かめるため。 */
  public static final String SECRET = "SECRET-35.6812N-139.7671E";

  private Pictures() {}

  /** 左上が赤、右上が緑、左下が青、右下が白の画像。向きを確かめるため。 */
  public static BufferedImage fourColors(int width, int height) {
    var image = new BufferedImage(width, height, BufferedImage.TYPE_3BYTE_BGR);
    var graphics = image.createGraphics();
    Color[] colors = {Color.RED, Color.GREEN, Color.BLUE, Color.WHITE};
    for (var i = 0; i < colors.length; i++) {
      graphics.setColor(colors[i]);
      var left = i % 2 == 0 ? 0 : width / 2;
      var top = i / 2 == 0 ? 0 : height / 2;
      graphics.fillRect(left, top, width - left, height - top);
    }
    graphics.dispose();
    return image;
  }

  /** 写真に似た、なめらかな模様に細かなざらつきを足した画像。同じ seed なら同じ画像になる。 */
  public static BufferedImage photo(int width, int height, int seed) {
    var image = new BufferedImage(width, height, BufferedImage.TYPE_3BYTE_BGR);
    var random = new Random(seed);
    var row = new int[width];
    for (var y = 0; y < height; y++) {
      for (var x = 0; x < width; x++) {
        var noise = random.nextInt(12);
        var red = 128 + (int) (100 * Math.sin((x + 37.0 * seed) * 12 / width)) + noise;
        var green = 128 + (int) (100 * Math.cos((y + 53.0 * seed) * 9 / height)) + noise;
        var blue = 110 + (int) (90 * Math.sin((x + y) * 7.0 / (width + height))) + noise;
        row[x] = (red << 16) | (green << 8) | blue;
      }
      image.setRGB(0, y, width, 1, row, 0, width);
    }
    return image;
  }

  public static byte[] jpeg(BufferedImage image) {
    return jpeg(image, 0.9f, false);
  }

  /**
   * JPEG にする。
   *
   * @param isProgressive 少しずつ鮮明になる形にするか
   */
  public static byte[] jpeg(BufferedImage image, float quality, boolean isProgressive) {
    return write(image, "jpeg", quality, isProgressive);
  }

  public static byte[] png(BufferedImage image) {
    return write(image, "png", 0, false);
  }

  private static byte[] write(
      BufferedImage image, String format, float quality, boolean isProgressive) {
    var writer = ImageIO.getImageWritersByFormatName(format).next();
    var parameters = writer.getDefaultWriteParam();
    if (format.equals("jpeg")) {
      parameters.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
      parameters.setCompressionQuality(quality);
      parameters.setProgressiveMode(
          isProgressive ? ImageWriteParam.MODE_DEFAULT : ImageWriteParam.MODE_DISABLED);
    }
    var bytes = new ByteArrayOutputStream();
    try (var output = new MemoryCacheImageOutputStream(bytes)) {
      writer.setOutput(output);
      writer.write(null, new IIOImage(image, null, null), parameters);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    } finally {
      writer.dispose();
    }
    return bytes.toByteArray();
  }

  public static BufferedImage read(byte[] file) {
    try {
      return ImageIO.read(new ByteArrayInputStream(file));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  // ---- 付いた情報 ----

  /** 向きと、撮った場所、機種、説明の文、小さな見本の画像の代わりの印を、JPEG に付ける。 */
  public static byte[] withCameraInformation(byte[] jpeg, int orientation) {
    return concat(
        slice(jpeg, 0, 2),
        jpegSegment(0xE1, exif(orientation)),
        jpegSegment(0xE1, ascii("http://ns.adobe.com/xap/1.0/\0" + SECRET)),
        jpegSegment(0xED, ascii("Photoshop 3.0\0" + SECRET)),
        jpegSegment(0xFE, ascii(SECRET)),
        slice(jpeg, 2, jpeg.length));
  }

  /** 中身をそのまま APP1 に入れる。おかしな向きの情報を作るため。 */
  public static byte[] withExif(byte[] jpeg, byte[] exif) {
    return concat(slice(jpeg, 0, 2), jpegSegment(0xE1, exif), slice(jpeg, 2, jpeg.length));
  }

  /** 向きと説明の文を持つ Exif。 */
  public static byte[] exif(int orientation) {
    var description = ascii(SECRET + "\0");
    var buffer = ByteBuffer.allocate(6 + 8 + 2 + 2 * 12 + 4 + description.length);
    buffer.put(ascii("Exif\0\0")).put(ascii("MM")).putShort((short) 42).putInt(8);
    buffer.putShort((short) 2);
    // 説明の文。値は目次の後ろに置く。
    buffer.putShort((short) 0x010E).putShort((short) 2).putInt(description.length).putInt(38);
    // 向き。値は目次の中に置く。
    buffer.putShort((short) 0x0112).putShort((short) 3).putInt(1);
    buffer.putShort((short) orientation).putShort((short) 0);
    buffer.putInt(0).put(description);
    return buffer.array();
  }

  public static byte[] jpegSegment(int marker, byte[] content) {
    var buffer = ByteBuffer.allocate(content.length + 4);
    buffer.put((byte) 0xFF).put((byte) marker).putShort((short) (content.length + 2)).put(content);
    return buffer.array();
  }

  /** JPEG の、縦と横を書いた所だけを書き換える。画素は増えない。 */
  public static byte[] jpegClaiming(byte[] jpeg, int width, int height) {
    var copy = jpeg.clone();
    for (var i = 2; i < copy.length; ) {
      var marker = copy[i + 1] & 0xFF;
      if (marker >= 0xC0 && marker <= 0xC2) {
        ByteBuffer.wrap(copy).putShort(i + 5, (short) height).putShort(i + 7, (short) width);
        return copy;
      }
      i += 2 + Short.toUnsignedInt(ByteBuffer.wrap(copy).getShort(i + 2));
    }
    throw new IllegalArgumentException("縦と横が見つかりません。");
  }

  /** PNG の、縦と横を書いた所だけを書き換える。 */
  public static byte[] pngClaiming(byte[] png, int width, int height) {
    var header = slice(png, 16, 29);
    ByteBuffer.wrap(header).putInt(0, width).putInt(4, height);
    return concat(slice(png, 0, 8), pngChunk("IHDR", header), slice(png, 33, png.length));
  }

  /** PNG の、縦と横の情報のすぐ後に、かたまりを 1 つ足す。 */
  public static byte[] withPngChunk(byte[] png, String type, byte[] content) {
    return concat(slice(png, 0, 33), pngChunk(type, content), slice(png, 33, png.length));
  }

  /** 圧縮すると小さい、とても長い説明の文。 */
  public static byte[] hugeCompressedText(int megabytes) {
    var bytes = new ByteArrayOutputStream();
    bytes.writeBytes(ascii("Comment\0\0"));
    try (var deflater = new DeflaterOutputStream(bytes)) {
      var block = new byte[1024 * 1024];
      for (var i = 0; i < megabytes; i++) {
        deflater.write(block);
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return bytes.toByteArray();
  }

  private static byte[] pngChunk(String type, byte[] content) {
    var crc = new CRC32();
    crc.update(ascii(type));
    crc.update(content);
    return ByteBuffer.allocate(content.length + 12)
        .putInt(content.length)
        .put(ascii(type))
        .put(content)
        .putInt((int) crc.getValue())
        .array();
  }

  // ---- バイトの並び ----

  public static byte[] ascii(String text) {
    return text.getBytes(StandardCharsets.ISO_8859_1);
  }

  public static byte[] slice(byte[] bytes, int from, int to) {
    return java.util.Arrays.copyOfRange(bytes, from, to);
  }

  public static byte[] concat(byte[]... parts) {
    var bytes = new ByteArrayOutputStream();
    for (var part : parts) {
      bytes.writeBytes(part);
    }
    return bytes.toByteArray();
  }
}
