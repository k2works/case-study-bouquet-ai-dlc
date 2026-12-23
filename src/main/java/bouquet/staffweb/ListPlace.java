package bouquet.staffweb;

import org.jspecify.annotations.Nullable;

/**
 * 一覧の場所。「停止中も示す」を選んだかどうかを、開いた先と、戻ってきたときに引き継ぐ（BR8.10）。
 *
 * @param path 一覧の画面の場所
 */
public record ListPlace(String path, boolean includesStopped) {

  static ListPlace of(String path, @Nullable String stopped) {
    return new ListPlace(path, "true".equals(stopped));
  }

  /** ほかの値のない場所の後に付ける文字。 */
  public String keep() {
    return includesStopped ? "?stopped=true" : "";
  }

  /** ほかの値がある場所の後に付ける文字。 */
  public String keepMore() {
    return includesStopped ? "&stopped=true" : "";
  }

  /** 選んだことも含む、一覧の場所。 */
  public String href() {
    return path + keep();
  }
}
