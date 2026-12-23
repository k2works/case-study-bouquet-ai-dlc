package bouquet.catalog;

/**
 * 画素を広げる前の確かめを通った写真。
 *
 * @param width ファイルの中での横の画素。向きを直す前
 * @param height ファイルの中での縦の画素。向きを直す前
 * @param orientation Exif の向きの番号（1 から 8）。付いていないか、おかしければ 1
 * @param scans 画素が何回に分けて書かれているか。少しずつ鮮明になる形の JPEG では 2 以上
 * @param pixels 画素と色の決まりだけを残したファイル。撮った場所などの付いた情報を含まない
 */
record CheckedPhoto(
    PhotoFormat format, int width, int height, int orientation, int scans, PhotoFile pixels) {

  int longSide() {
    return Math.max(width, height);
  }
}
