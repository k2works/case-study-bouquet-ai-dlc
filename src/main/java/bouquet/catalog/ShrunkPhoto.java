package bouquet.catalog;

/**
 * 保存する形にした写真（BR9.2）。
 *
 * @param format large の形式。受け取ったときと同じ
 * @param small 一覧に使う小さい写真。いつも JPEG
 */
record ShrunkPhoto(PhotoFormat format, PhotoFile large, PhotoFile small) {}
