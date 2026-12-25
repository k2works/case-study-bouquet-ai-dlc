package com.example.bouquet.productcatalog.domain;

/** JPEG と PNG の画像の全体を読み解く。読み解けなければ例外を出す（SC8）。 */
@FunctionalInterface
public interface ImageDecoder {

  /** 広げた画像の画素数の上限。 */
  long DECODED_PIXELS = 4_000_000;

  /** 読み解く。 */
  void decode(byte[] bytes, PhotoDimensions dimensions) throws Exception;

  /** 標準の部品（ImageIO）で読み解く。 */
  static ImageDecoder standard() {
    return new StandardImageDecoder();
  }

  /** 広げた画像の画素数が上限以下になる、いちばん小さい間引きの割合。 */
  static int subsampling(PhotoDimensions dimensions) {
    int step = 1;
    while (Math.ceilDiv(dimensions.width(), step) * Math.ceilDiv(dimensions.height(), step)
        > DECODED_PIXELS) {
      step++;
    }
    return step;
  }
}
