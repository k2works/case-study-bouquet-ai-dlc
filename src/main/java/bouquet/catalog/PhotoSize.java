package bouquet.catalog;

/** 1 枚の写真に付く、2 つのファイルの見分け。 */
public enum PhotoSize {
  /** 長い辺が 1,600 ピクセルまで。 */
  LARGE,
  /** 一覧に使う。長い辺が 320 ピクセルまでで、いつも JPEG。 */
  SMALL
}
