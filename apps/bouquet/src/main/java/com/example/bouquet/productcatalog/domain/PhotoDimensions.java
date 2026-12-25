package com.example.bouquet.productcatalog.domain;

/**
 * 写真の幅と高さ。頭の部分から読んだもの。
 *
 * @param width 幅
 * @param height 高さ
 */
public record PhotoDimensions(long width, long height) {

  /** 画素数。 */
  public long pixels() {
    return width * height;
  }
}
