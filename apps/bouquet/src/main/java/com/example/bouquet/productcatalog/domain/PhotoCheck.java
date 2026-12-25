package com.example.bouquet.productcatalog.domain;

import com.example.bouquet.shared.FieldError;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 写真を確かめる（BR20.1、BR20.2、SD19）。確かめの順番は PD14 のとおり 1 か所にまとめる。
 *
 * <ol>
 *   <li>先頭の印で形式を決める
 *   <li>バイト数を確かめる
 *   <li>頭の部分から幅と高さを読み、画素数を確かめる。ここまでは画像を広げない
 *   <li>全体を確かめる。JPEG と PNG は間引いて読み解く
 * </ol>
 */
public final class PhotoCheck {

  /** バイト数の上限（BR20.1）。 */
  public static final int MAX_BYTES = 5_000_000;

  /** 画素数の上限（BR20.1）。 */
  public static final int MAX_PIXELS = 50_000_000;

  /**
   * プログレッシブの JPEG の画素数の上限（BR20.1）。標準の部品は、間引いても Java の外に画像全体の分の置き場を取るため、1 件 64 MB に収まる値にする （SC8）。
   */
  public static final int MAX_PROGRESSIVE_JPEG_PIXELS = 12_000_000;

  private final ImageDecoder decoder;

  /** 標準の部品で読み解く。 */
  public PhotoCheck() {
    this(ImageDecoder.standard());
  }

  /** 読み解き方を決める。席を待ってから読み解くときや、試験で読み解きの失敗を起こすときに使う。 */
  public PhotoCheck(ImageDecoder decoder) {
    this.decoder = decoder;
  }

  /**
   * 確かめる。メモリーが足りない誤り（{@link OutOfMemoryError}）は受け止めずに出す（OD7）。
   *
   * @param bytes 写真のバイト
   * @param screenUnreadable 画面で読めなかった印があるか（BR20.2）
   */
  public PhotoCheckResult check(byte[] bytes, boolean screenUnreadable) {
    Optional<PhotoFormat> format = PhotoBytes.format(bytes);
    List<FieldError> errors = new ArrayList<>();
    if (format.isEmpty()) {
      errors.add(FieldError.photoFormat());
    }
    if (bytes.length > MAX_BYTES) {
      errors.add(FieldError.photoTooLarge(MAX_BYTES));
    }
    if (!errors.isEmpty()) {
      return new PhotoCheckResult.Invalid(errors);
    }
    return checkContent(format.orElseThrow(), bytes, screenUnreadable);
  }

  private PhotoCheckResult checkContent(
      PhotoFormat format, byte[] bytes, boolean screenUnreadable) {
    Optional<PhotoDimensions> dimensions = header(format, bytes);
    if (dimensions.isEmpty() || dimensions.get().width() <= 0 || dimensions.get().height() <= 0) {
      return unreadable();
    }
    PhotoDimensions size = dimensions.get();
    int pixelLimit = pixelLimit(format, bytes);
    if (size.pixels() > pixelLimit) {
      return new PhotoCheckResult.Invalid(List.of(FieldError.photoTooLarge(pixelLimit)));
    }
    if (screenUnreadable || !readable(format, bytes, size)) {
      return unreadable();
    }
    return new PhotoCheckResult.Ok(format, (int) size.width(), (int) size.height());
  }

  private static int pixelLimit(PhotoFormat format, byte[] bytes) {
    return format == PhotoFormat.JPEG && JpegPhoto.progressive(bytes)
        ? MAX_PROGRESSIVE_JPEG_PIXELS
        : MAX_PIXELS;
  }

  private static Optional<PhotoDimensions> header(PhotoFormat format, byte[] bytes) {
    return switch (format) {
      case JPEG -> JpegPhoto.dimensions(bytes);
      case PNG -> PngPhoto.dimensions(bytes);
      case WEBP -> WebpPhoto.dimensions(bytes);
    };
  }

  private boolean readable(PhotoFormat format, byte[] bytes, PhotoDimensions size) {
    return switch (format) {
      case JPEG -> decodes(bytes, size);
      case PNG -> PngPhoto.wellFormed(bytes) && decodes(bytes, size);
      // 組み立ては頭の部分を読むときに確かめた。標準の部品に WebP を読み解くものはない
      case WEBP -> true;
    };
  }

  private boolean decodes(byte[] bytes, PhotoDimensions size) {
    try {
      decoder.decode(bytes, size);
      return true;
    } catch (PhotoDecoderBusy busy) {
      // 席が空かなかったのは写真の誤りではないので、呼んだ側に任せる（SC7）
      throw busy;
    } catch (Exception failure) {
      // 標準の部品の例外は、どれも「読めない写真」とする。Error（メモリー不足など）は受け止めない
      return false;
    }
  }

  private static PhotoCheckResult unreadable() {
    return new PhotoCheckResult.Invalid(List.of(FieldError.photoUnreadable()));
  }
}
