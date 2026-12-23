package bouquet.catalog;

/** 受け付ける写真の形式（BR9.1）。 */
public enum PhotoFormat {
  JPEG("jpeg", ".jpg", "image/jpeg"),
  PNG("png", ".png", "image/png");

  private final String code;
  private final String extension;
  private final String contentType;

  PhotoFormat(String code, String extension, String contentType) {
    this.code = code;
    this.extension = extension;
    this.contentType = contentType;
  }

  /** 保存場所に残す名前。画像を読み書きする Java の部品の名前と同じ。 */
  String code() {
    return code;
  }

  String extension() {
    return extension;
  }

  /** ブラウザに伝える種類。 */
  public String contentType() {
    return contentType;
  }

  static PhotoFormat ofCode(String code) {
    for (var format : values()) {
      if (format.code.equals(code)) {
        return format;
      }
    }
    throw new IllegalArgumentException("知らない写真の形式です: " + code);
  }
}
