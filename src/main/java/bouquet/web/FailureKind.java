package bouquet.web;

/** 失敗の画面の種類。社内と得意先の両方が使う、状態の番号と文言だけを持つ。 */
public interface FailureKind {
  int status();

  String message();

  String name();
}
