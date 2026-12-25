package com.example.bouquet;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/**
 * 試験の写真を、標準の部品で色と図形から作る（SD19、NFR8.6）。壊れた写真は、作った写真のバイトを切ったり書き換えたりして作る。
 *
 * <p>WebP は標準の部品で書けないので、ファイルの組み立てだけを手で作る。
 */
public final class TestPhotos {

  private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'};

  private TestPhotos() {}

  /** 色と図形から作った、決めた大きさの画像。 */
  public static BufferedImage picture(int width, int height) {
    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    Graphics2D graphics = image.createGraphics();
    graphics.setColor(new Color(0xf4, 0xc2, 0xc2));
    graphics.fillRect(0, 0, width, height);
    graphics.setColor(new Color(0xc0, 0x30, 0x50));
    graphics.fillOval(width / 4, height / 4, width / 2, height / 2);
    graphics.setColor(new Color(0x30, 0x80, 0x40));
    graphics.fillRect(width / 2 - 2, height / 2, 4, height / 2);
    graphics.dispose();
    return image;
  }

  /** JPEG の写真。 */
  public static byte[] jpeg(int width, int height) {
    return write(picture(width, height), "jpeg");
  }

  /** プログレッシブの JPEG の写真。頭の部分の区切りは SOF2 になる。 */
  public static byte[] progressiveJpeg(int width, int height) {
    ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (MemoryCacheImageOutputStream output = new MemoryCacheImageOutputStream(out)) {
      writer.setOutput(output);
      ImageWriteParam param = writer.getDefaultWriteParam();
      param.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
      writer.write(null, new IIOImage(picture(width, height), null, null), param);
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    } finally {
      writer.dispose();
    }
    return out.toByteArray();
  }

  /** PNG の写真。 */
  public static byte[] png(int width, int height) {
    return write(picture(width, height), "png");
  }

  /** PNG の写真に、画像には使わない区切りを足して、ちょうど決めた大きさにする。 */
  public static byte[] pngOfSize(int size) {
    byte[] png = png(32, 24);
    int iend = png.length - 12;
    // 区切りの長さ、種類、確かめの値で 12 バイト
    byte[] filler = chunk("zzZz", new byte[size - png.length - 12]);
    byte[] result = new byte[size];
    System.arraycopy(png, 0, result, 0, iend);
    System.arraycopy(filler, 0, result, iend, filler.length);
    System.arraycopy(png, iend, result, iend + filler.length, 12);
    return result;
  }

  /** 頭の部分だけの PNG。画素はない。 */
  public static byte[] pngHeaderOnly(int width, int height) {
    ByteBuffer header = ByteBuffer.allocate(13).order(ByteOrder.BIG_ENDIAN);
    header.putInt(width).putInt(height).put((byte) 8).put((byte) 2).put(new byte[3]);
    return concat(PNG_SIGNATURE, chunk("IHDR", header.array()), chunk("IEND", new byte[0]));
  }

  /** PNG の区切り。長さ、種類、中身、確かめの値（CRC）。 */
  public static byte[] chunk(String type, byte[] data) {
    byte[] typeBytes = type.getBytes(StandardCharsets.US_ASCII);
    CRC32 crc = new CRC32();
    crc.update(typeBytes);
    crc.update(data);
    return ByteBuffer.allocate(12 + data.length)
        .order(ByteOrder.BIG_ENDIAN)
        .putInt(data.length)
        .put(typeBytes)
        .put(data)
        .putInt((int) crc.getValue())
        .array();
  }

  /** JPEG の、幅と高さを書き換えたもの。画素はそのまま。SOF0 と、プログレッシブの SOF2 を書き換える。 */
  public static byte[] jpegWithSize(byte[] jpeg, int width, int height) {
    byte[] patched = jpeg.clone();
    for (int i = 2; i < patched.length - 9; i++) {
      int marker = patched[i + 1] & 0xff;
      if ((patched[i] & 0xff) == 0xff && (marker == 0xc0 || marker == 0xc2)) {
        putShort(patched, i + 5, height);
        putShort(patched, i + 7, width);
        return patched;
      }
    }
    throw new IllegalArgumentException("SOF0 と SOF2 がありません");
  }

  /** 先頭から決めたバイト数だけを残す。 */
  public static byte[] cut(byte[] bytes, int length) {
    return Arrays.copyOf(bytes, length);
  }

  /** 決めた場所のバイトを書き換える。 */
  public static byte[] flip(byte[] bytes, int index) {
    byte[] changed = bytes.clone();
    changed[index] = (byte) (changed[index] ^ 0x5a);
    return changed;
  }

  /** 損失のある WebP（VP8）の組み立て。 */
  public static byte[] webpLossy(int width, int height) {
    return riff(webpChunk("VP8 ", vp8(width, height)));
  }

  /** 損失のない WebP（VP8L）の組み立て。 */
  public static byte[] webpLossless(int width, int height) {
    ByteBuffer data = ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN);
    data.put((byte) 0x2f);
    data.putInt(((width - 1) & 0x3fff) | (((height - 1) & 0x3fff) << 14));
    return riff(webpChunk("VP8L", data.array()));
  }

  /** 広げた WebP（VP8X）の組み立て。続けて VP8 の区切りを持つ。 */
  public static byte[] webpExtended(int width, int height) {
    byte[] header = new byte[10];
    putInt24(header, 4, width - 1);
    putInt24(header, 7, height - 1);
    return riff(concat(webpChunk("VP8X", header), webpChunk("VP8 ", vp8(width, height))));
  }

  /** 区切りを並べて、RIFF の頭を付ける。 */
  public static byte[] riff(byte[] chunks) {
    ByteBuffer head = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
    head.put("RIFF".getBytes(StandardCharsets.US_ASCII));
    head.putInt(chunks.length + 4);
    head.put("WEBP".getBytes(StandardCharsets.US_ASCII));
    return concat(head.array(), chunks);
  }

  /** WebP の区切り。中身の長さが奇数なら 1 バイト足す。 */
  public static byte[] webpChunk(String type, byte[] data) {
    ByteBuffer chunk =
        ByteBuffer.allocate(8 + data.length + (data.length % 2)).order(ByteOrder.LITTLE_ENDIAN);
    chunk.put(type.getBytes(StandardCharsets.US_ASCII)).putInt(data.length).put(data);
    return chunk.array();
  }

  private static byte[] vp8(int width, int height) {
    ByteBuffer data = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN);
    data.put(new byte[] {0x10, 0x02, 0x00, (byte) 0x9d, 0x01, 0x2a});
    data.putShort((short) (width & 0x3fff)).putShort((short) (height & 0x3fff));
    return data.array();
  }

  /** バイトの並びをつなぐ。 */
  public static byte[] concat(byte[]... parts) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    for (byte[] part : parts) {
      out.writeBytes(part);
    }
    return out.toByteArray();
  }

  private static void putShort(byte[] bytes, int index, int value) {
    bytes[index] = (byte) (value >> 8);
    bytes[index + 1] = (byte) value;
  }

  private static void putInt24(byte[] bytes, int index, int value) {
    bytes[index] = (byte) value;
    bytes[index + 1] = (byte) (value >> 8);
    bytes[index + 2] = (byte) (value >> 16);
  }

  private static byte[] write(BufferedImage image, String format) {
    try {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      if (!ImageIO.write(image, format, out)) {
        throw new IllegalStateException(format + " を書けません");
      }
      return out.toByteArray();
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }
}
