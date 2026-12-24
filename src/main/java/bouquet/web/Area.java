package bouquet.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.jspecify.annotations.Nullable;
import org.springframework.web.servlet.ModelAndView;

/**
 * 入口の違い（社内と得意先）を、共通の部品に渡す口。
 *
 * <p>実装は、社内の画面（staffweb）と得意先の画面（customerweb）の中にあり、共通の部品は Spring が渡す一覧だけを知る。
 */
public interface Area {
  /** その入口の経路か。社内は /shop の外のすべて、得意先は /shop の下。 */
  boolean covers(String path);

  /** 要求の記録に出す、操作する人の項目名。 */
  String actorKey();

  /** ログインの値の Cookie があるか。ログインしていない人の大きな本体を、読む前に断る確かめに使う。 */
  boolean hasSessionCookie(HttpServletRequest request);

  /** 未ログインの行き先。 */
  String loginPath();

  /** ログインを求める。 */
  void requireLogin(HttpServletRequest request, HttpServletResponse response);

  /** 本体を読む前に分かる断り（大きさ、種類）。受け付けられるなら null。 */
  @Nullable FailureKind checkRequest(HttpServletRequest request);

  /** 本体が大きすぎたときの失敗の種類。 */
  FailureKind tooLarge(HttpServletRequest request);

  /** 失敗の画面に進める。画面そのものは {@link #failureScreen} が作る。 */
  void send(FailureKind kind, HttpServletRequest request, HttpServletResponse response, int status)
      throws IOException;

  /** 失敗の画面を作る。{@link #send} で送られた種類と、状態の番号から作る。 */
  ModelAndView failureScreen(HttpServletRequest request, int status);

  /** 状態の番号が決まった種類の失敗の画面に進める。 */
  default void send(FailureKind kind, HttpServletRequest request, HttpServletResponse response)
      throws IOException {
    send(kind, request, response, kind.status());
  }
}
