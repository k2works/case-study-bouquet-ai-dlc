package com.example.bouquet.productcatalog.domain;

/** 受け付ける写真の形式（BR20.1）。 */
public enum PhotoFormat {
  /** JPEG。 */
  JPEG("jpeg", "image/jpeg"),
  /** PNG。 */
  PNG("png", "image/png"),
  /** WebP。 */
  WEBP("webp", "image/webp");

  private final String code;
  private final String mediaType;

  PhotoFormat(String code, String mediaType) {
    this.code = code;
    this.mediaType = mediaType;
  }

  /** 保存するときの名前。 */
  public String code() {
    return code;
  }

  /** 返すときに宣言する種類。 */
  public String mediaType() {
    return mediaType;
  }
}
