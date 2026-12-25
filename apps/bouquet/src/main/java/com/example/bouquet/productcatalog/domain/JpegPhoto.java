package com.example.bouquet.productcatalog.domain;

import java.util.Optional;

/** JPEG の頭の部分から、幅と高さと、プログレッシブかを読む（PD14 の 3）。全体は {@link ImageDecoder} で読む。 */
final class JpegPhoto {

  private static final int MARKER = 0xff;
  private static final int START_OF_SCAN = 0xda;

  private JpegPhoto() {}

  /** 画素の前にある SOF の区切りから読む。見つからなければ空。 */
  static Optional<PhotoDimensions> dimensions(byte[] bytes) {
    return startOfFrame(bytes).flatMap(offset -> frame(bytes, offset));
  }

  /** SOF の区切りが、プログレッシブ（SOF2、SOF6、SOF10、SOF14）か。区切りが見つからなければ偽（BR20.1）。 */
  static boolean progressive(byte[] bytes) {
    return startOfFrame(bytes)
        .map(offset -> (PhotoBytes.unsigned(bytes, offset + 1) & 0x03) == 0x02)
        .orElse(false);
  }

  /** SOF の区切りの位置。見つからなければ空。 */
  private static Optional<Integer> startOfFrame(byte[] bytes) {
    int offset = 2;
    while (PhotoBytes.fits(bytes, offset, 4) && PhotoBytes.unsigned(bytes, offset) == MARKER) {
      int marker = PhotoBytes.unsigned(bytes, offset + 1);
      int length = PhotoBytes.bigEndian16(bytes, offset + 2);
      if (marker == START_OF_SCAN || length < 2 || !PhotoBytes.fits(bytes, offset + 2, length)) {
        return Optional.empty();
      }
      if (isStartOfFrame(marker)) {
        return Optional.of(offset);
      }
      offset += 2 + length;
    }
    return Optional.empty();
  }

  private static Optional<PhotoDimensions> frame(byte[] bytes, int offset) {
    if (PhotoBytes.bigEndian16(bytes, offset + 2) < 7) {
      return Optional.empty();
    }
    int height = PhotoBytes.bigEndian16(bytes, offset + 5);
    int width = PhotoBytes.bigEndian16(bytes, offset + 7);
    return Optional.of(new PhotoDimensions(width, height));
  }

  /** SOF0 から SOF15。ただしハフマン表（C4）、算術符号の決まり（CC）、予約（C8）を除く。 */
  private static boolean isStartOfFrame(int marker) {
    return marker >= 0xc0 && marker <= 0xcf && marker != 0xc4 && marker != 0xc8 && marker != 0xcc;
  }
}
