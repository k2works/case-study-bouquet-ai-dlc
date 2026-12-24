package bouquet.staffweb;

import bouquet.web.SafeReturn;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/** ログインの後に進む先（NFR3.6）。進んでよい場所の判定は共通の {@link SafeReturn} が行い、進む先がないときの画面（S8）だけをここで決める。 */
@Component
class ReturnPath {
  /** 進む先がないときの画面（S8）。 */
  static final String HOME = "/basic-info/products";

  private final SafeReturn safeReturn;

  ReturnPath(SafeReturn safeReturn) {
    this.safeReturn = safeReturn;
  }

  /** 進んでよい場所ならそのまま、ほかは S8 を返す。 */
  String resolve(@Nullable String next) {
    return safeReturn.resolve(next, HOME);
  }

  /** path に、進む先を付ける。進んでよい場所でなければ付けない。 */
  String append(String path, @Nullable String next) {
    return safeReturn.append(path, next);
  }
}
