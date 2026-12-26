package com.example.bouquet;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/** 速さとメモリーを測るための、架空の大きな写真（U3 の NFR1.11、NFR1.12、SC8）。 */
public final class PerfPhotos {

  /** 受け付ける大きさの上限。 */
  public static final int MAX_BYTES = 5_000_000;

  /** ふつうの写真の画素数（1,200 万画素）。 */
  public static final int NORMAL_WIDTH = 4_000;

  public static final int NORMAL_HEIGHT = 3_000;

  /** 上限の写真の画素数（5,000 万画素）。 */
  public static final int LARGE_WIDTH = 10_000;

  public static final int LARGE_HEIGHT = 5_000;

  /** プログレッシブの JPEG の上限の画素数（1,000 万画素）の幅と高さ（BR20.1）。 */
  public static final int PROGRESSIVE_LIMIT_WIDTH = 4_000;

  public static final int PROGRESSIVE_LIMIT_HEIGHT = 2_500;

  private static final int SEED = 20_261_223;

  private static final Map<String, byte[]> MADE = new ConcurrentHashMap<>();

  private PerfPhotos() {}

  /** 1,200 万画素で、5 MB 近くの JPEG。画像に細かい揺らぎを入れて、圧縮の割合を決める。作るのに時間がかかるので、1 度だけ作る。 */
  public static byte[] normalJpeg() {
    return MADE.computeIfAbsent(
        "normalJpeg", _ -> nearLimit(noisy(NORMAL_WIDTH, NORMAL_HEIGHT), false));
  }

  /** 1,200 万画素で、区切りを足してちょうど 5 MB 近くにした PNG。 */
  public static byte[] normalPng() {
    return MADE.computeIfAbsent(
        "normalPng", _ -> padded(TestPhotos.png(NORMAL_WIDTH, NORMAL_HEIGHT), MAX_BYTES - 1_000));
  }

  /** 5,000 万画素の JPEG。 */
  public static byte[] largeJpeg() {
    return MADE.computeIfAbsent(
        "largeJpeg", _ -> nearLimit(TestPhotos.picture(LARGE_WIDTH, LARGE_HEIGHT), false));
  }

  /** 上限の 1,000 万画素ちょうどのプログレッシブの JPEG（BR20.1）。 */
  public static byte[] largeProgressiveJpeg() {
    return progressiveJpeg(PROGRESSIVE_LIMIT_WIDTH, PROGRESSIVE_LIMIT_HEIGHT);
  }

  /** 決めた画素数のプログレッシブの JPEG。上限を超える写真を断るときのメモリーを測るためにも使う。 */
  public static byte[] progressiveJpeg(int width, int height) {
    return MADE.computeIfAbsent(
        "progressiveJpeg" + width + "x" + height,
        _ -> nearLimit(TestPhotos.picture(width, height), true));
  }

  /** 5 MB に収まる、最も画素の多い PNG。上限の 5,000 万画素にする。 */
  public static byte[] largePng() {
    return MADE.computeIfAbsent("largePng", _ -> TestPhotos.png(LARGE_WIDTH, LARGE_HEIGHT));
  }

  /** 揺らぎを入れた画像。決めた種から作るので、毎回同じになる。 */
  private static BufferedImage noisy(int width, int height) {
    BufferedImage image = TestPhotos.picture(width, height);
    Random random = new Random(SEED);
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        int shift = random.nextInt(48) - 24;
        int rgb = image.getRGB(x, y);
        image.setRGB(
            x,
            y,
            shifted(rgb >> 16, shift) << 16 | shifted(rgb >> 8, shift) << 8 | shifted(rgb, shift));
      }
    }
    return image;
  }

  private static int shifted(int channel, int shift) {
    return Math.clamp((channel & 0xFF) + shift, 0, 255);
  }

  /** 上限を超えない範囲で、いちばん大きくなる品質を探す。 */
  private static byte[] nearLimit(BufferedImage image, boolean progressive) {
    float low = 0.3f;
    float high = 1.0f;
    byte[] best = jpeg(image, progressive, low);
    for (int step = 0; step < 8; step++) {
      float middle = (low + high) / 2;
      byte[] tried = jpeg(image, progressive, middle);
      if (tried.length <= MAX_BYTES) {
        best = tried;
        low = middle;
      } else {
        high = middle;
      }
    }
    return best;
  }

  private static byte[] jpeg(BufferedImage image, boolean progressive, float quality) {
    ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (MemoryCacheImageOutputStream output = new MemoryCacheImageOutputStream(bytes)) {
      writer.setOutput(output);
      ImageWriteParam param = writer.getDefaultWriteParam();
      param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
      param.setCompressionQuality(quality);
      if (progressive) {
        param.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
      }
      writer.write(null, new IIOImage(image, null, null), param);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    } finally {
      writer.dispose();
    }
    return bytes.toByteArray();
  }

  /** PNG の終わりの区切りの前に、画像には使わない区切りを足して、決めた大きさにする。 */
  private static byte[] padded(byte[] png, int size) {
    int iend = png.length - 12;
    byte[] filler = TestPhotos.chunk("zzZz", new byte[size - png.length - 12]);
    return TestPhotos.concat(
        Arrays.copyOfRange(png, 0, iend), filler, Arrays.copyOfRange(png, iend, png.length));
  }
}
