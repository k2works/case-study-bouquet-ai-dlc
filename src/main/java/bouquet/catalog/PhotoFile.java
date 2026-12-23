package bouquet.catalog;

/** 写真 1 枚のファイルの中身。受け取った後は変えない。記録に出ても、大きさだけが残る。 */
public final class PhotoFile {
  private final byte[] bytes;

  public PhotoFile(byte[] bytes) {
    this.bytes = bytes.clone();
  }

  public int size() {
    return bytes.length;
  }

  public byte[] toBytes() {
    return bytes.clone();
  }

  @Override
  public String toString() {
    return "写真（" + bytes.length + " バイト）";
  }
}
