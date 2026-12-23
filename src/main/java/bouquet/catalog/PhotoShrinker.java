package bouquet.catalog;

import bouquet.shared.FieldErrors;
import bouquet.shared.Result;
import bouquet.shared.database.ConcurrencyLimit;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.BufferUnderflowException;
import java.time.Duration;
import java.util.Arrays;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * 受け取った写真を確かめ、保存する形に縮める（BR9.1、BR9.2）。
 *
 * <p>画素だけを新しい画像に描き写して書き出すため、付いた情報も、元のファイルのバイトも残らない。
 */
@Component
class PhotoShrinker {
  static final String FIELD = "photo";

  private static final int MEGABYTE = 1024 * 1024;
  private static final int MAX_MEGABYTES = 5;
  private static final long MAX_PIXELS = 50_000_000;

  /** 細長い画像は、画素が少なくても、1 行を広げるだけで大きなメモリを使う。 */
  private static final int MAX_SIDE = 20_000;

  private static final int LARGE = 1600;
  private static final int SMALL = 320;
  private static final float LARGE_QUALITY = 0.85f;
  private static final float SMALL_QUALITY = 0.8f;

  private static final byte[] JPEG_START = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
  private static final byte[] PNG_START = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

  private final ConcurrencyLimit limit;

  PhotoShrinker() {
    this(new ConcurrencyLimit(1, Duration.ofSeconds(10)));
  }

  PhotoShrinker(ConcurrencyLimit limit) {
    this.limit = limit;
  }

  // ---- 広げる前の確かめ ----

  /** 大きさ、形式、画素を、画素を広げずに確かめる。形式は、名前や送られた種類ではなく中身で決める。 */
  Result<CheckedPhoto> check(PhotoFile file) {
    if (file.size() > MAX_MEGABYTES * MEGABYTE) {
      return refuse(tooLarge(file.size()));
    }
    var bytes = file.toBytes();
    var isJpeg = startsWith(bytes, JPEG_START);
    if (!isJpeg && !startsWith(bytes, PNG_START)) {
      return refuse("JPEGか PNGの写真を選んでください。");
    }
    CheckedPhoto photo;
    try {
      photo = isJpeg ? JpegParts.read(bytes) : PngParts.read(bytes);
    } catch (UnreadablePhotoException
        | BufferUnderflowException
        | IllegalArgumentException
        | IndexOutOfBoundsException
        | ArithmeticException _) {
      // どれも、ファイルが途中で切れているか、長さがおかしいことを示す。
      return unreadable();
    }
    if ((long) photo.width() * photo.height() > MAX_PIXELS || photo.longSide() > MAX_SIDE) {
      return refuse("写真の画素が多すぎます。小さくしてから選んでください。");
    }
    return Result.done(photo);
  }

  /** 上限を超えたことが「5MBです」と見えないよう、切り上げて示す。 */
  private static String tooLarge(int size) {
    return "写真は %dMBまでです。選んだ写真は %dMBです。".formatted(MAX_MEGABYTES, Math.ceilDiv(size, MEGABYTE));
  }

  private static boolean startsWith(byte[] bytes, byte[] start) {
    return bytes.length >= start.length
        && Arrays.equals(bytes, 0, start.length, start, 0, start.length);
  }

  private static <T> Result<T> unreadable() {
    return refuse("この写真は読み込めませんでした。別の写真を選んでください。");
  }

  private static <T> Result<T> refuse(String message) {
    var errors = new FieldErrors();
    errors.add(FIELD, message);
    return errors.toResult();
  }

  // ---- 縮める ----

  /**
   * 向きを直し、大きい写真と小さい写真を作る。
   *
   * <p>広げた画素でメモリを使い切らないよう、1 枚ずつ行う。10 秒待っても順番が来なければ BusyException になる。保存場所へのつなぎを取る前に呼ぶ。
   */
  Result<ShrunkPhoto> shrink(CheckedPhoto photo) {
    return limit.run(() -> {
      try {
        return Result.done(shrinkAlone(photo));
      } catch (UnreadablePhotoException _) {
        return unreadable();
      }
    });
  }

  private static ShrunkPhoto shrinkAlone(CheckedPhoto photo) {
    var isPng = photo.format() == PhotoFormat.PNG;
    var large = drawUpright(decode(photo), photo);
    var largeFile = isPng ? write(large, "png", null) : write(large, "jpeg", LARGE_QUALITY);
    var smallFile = write(reduceToSmall(large), "jpeg", SMALL_QUALITY);
    return new ShrunkPhoto(photo.format(), largeFile, smallFile);
  }

  /** 画素を広げる。大きな写真は、縮めた後も 1,600 を下回らない範囲で、間引きながら読む。 */
  private static BufferedImage decode(CheckedPhoto photo) {
    var reader = ImageIO.getImageReadersByFormatName(photo.format().code()).next();
    var bytes = new ByteArrayInputStream(photo.pixels().toBytes());
    try (var input = new MemoryCacheImageInputStream(bytes)) {
      reader.setInput(input, true, true);
      var parameters = reader.getDefaultReadParam();
      var step = Math.max(1, photo.longSide() / LARGE);
      parameters.setSourceSubsampling(step, step, 0, 0);
      if (photo.scans() > 1) {
        // 途中の鮮明さの画像を作らず、最後の 1 回だけを作る。
        parameters.setSourceProgressivePasses(photo.scans() - 1, 1);
      }
      return reader.read(0, parameters);
    } catch (IOException | RuntimeException e) {
      // 画像の読み手は、壊れた画素に、さまざまな型の例外を投げる。
      throw new UnreadablePhotoException("画素を広げられませんでした。", e);
    } finally {
      reader.dispose();
    }
  }

  /** 標準の色（sRGB）の新しい画像に、向きを直し、長い辺を 1,600 までに縮めて描く。 */
  private static BufferedImage drawUpright(BufferedImage image, CheckedPhoto photo) {
    var scale = Math.min(1.0, (double) LARGE / photo.longSide());
    var width = scaled(photo.width(), scale);
    var height = scaled(photo.height(), scale);
    var isTurned = photo.orientation() >= 5;
    var target =
        new BufferedImage(
            isTurned ? height : width,
            isTurned ? width : height,
            image.getColorModel().hasAlpha()
                ? BufferedImage.TYPE_INT_ARGB
                : BufferedImage.TYPE_3BYTE_BGR);
    var transform = upright(photo.orientation(), width, height);
    transform.scale((double) width / image.getWidth(), (double) height / image.getHeight());
    draw(image, target, transform);
    return target;
  }

  /** ファイルの中の位置を、向きを直した後の位置に移す。 */
  private static AffineTransform upright(int orientation, int width, int height) {
    return switch (orientation) {
      case 2 -> new AffineTransform(-1, 0, 0, 1, width, 0);
      case 3 -> new AffineTransform(-1, 0, 0, -1, width, height);
      case 4 -> new AffineTransform(1, 0, 0, -1, 0, height);
      case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
      case 6 -> new AffineTransform(0, 1, -1, 0, height, 0);
      case 7 -> new AffineTransform(0, -1, -1, 0, height, width);
      case 8 -> new AffineTransform(0, -1, 1, 0, 0, width);
      default -> new AffineTransform();
    };
  }

  /** 長い辺を 320 までに縮める。透けている所は白で埋める。細かな模様がちらつかないよう、半分ずつ縮める。 */
  private static BufferedImage reduceToSmall(BufferedImage large) {
    var scale = Math.min(1.0, (double) SMALL / Math.max(large.getWidth(), large.getHeight()));
    var width = scaled(large.getWidth(), scale);
    var height = scaled(large.getHeight(), scale);
    var image = large;
    while (Math.max(image.getWidth(), image.getHeight()) > SMALL * 2) {
      image = onWhite(image, scaled(image.getWidth(), 0.5), scaled(image.getHeight(), 0.5));
    }
    return onWhite(image, width, height);
  }

  private static BufferedImage onWhite(BufferedImage image, int width, int height) {
    var target = new BufferedImage(width, height, BufferedImage.TYPE_3BYTE_BGR);
    var graphics = target.createGraphics();
    graphics.setColor(Color.WHITE);
    graphics.fillRect(0, 0, width, height);
    graphics.dispose();
    var scale =
        AffineTransform.getScaleInstance(
            (double) width / image.getWidth(), (double) height / image.getHeight());
    draw(image, target, scale);
    return target;
  }

  private static int scaled(int length, double scale) {
    return Math.max(1, (int) Math.round(length * scale));
  }

  private static void draw(BufferedImage image, BufferedImage target, AffineTransform transform) {
    var graphics = target.createGraphics();
    graphics.setRenderingHint(
        RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    try {
      graphics.drawImage(image, transform, null);
    } finally {
      graphics.dispose();
    }
  }

  private static PhotoFile write(BufferedImage image, String format, @Nullable Float quality) {
    var writer = ImageIO.getImageWritersByFormatName(format).next();
    var parameters = writer.getDefaultWriteParam();
    if (quality != null) {
      parameters.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
      parameters.setCompressionQuality(quality);
    }
    var bytes = new ByteArrayOutputStream();
    try (var output = new MemoryCacheImageOutputStream(bytes)) {
      writer.setOutput(output);
      writer.write(null, new IIOImage(image, null, null), parameters);
    } catch (IOException e) {
      // メモリの上に書くため、起きるのは仕組みの失敗だけ。
      throw new UncheckedIOException(e);
    } finally {
      writer.dispose();
    }
    return new PhotoFile(bytes.toByteArray());
  }
}
