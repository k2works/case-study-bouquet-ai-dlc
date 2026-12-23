package bouquet.catalog;

import org.jspecify.annotations.Nullable;

/**
 * 商品の写真の、入れられる項目。
 *
 * @param description 写真の説明。空なら、示すときに商品の名称を使う（BR9.4）
 * @param isRemoved 今の写真を外すか。新しい写真も選んでいれば、新しい写真に替える
 * @param file 新しく選んだ写真。選んでいなければ null で、今の写真のままとする
 */
public record PhotoInput(String description, boolean isRemoved, @Nullable PhotoFile file) {
  /** 写真を選ばず、説明も入れない。 */
  public static final PhotoInput NONE = new PhotoInput("", false, null);
}
