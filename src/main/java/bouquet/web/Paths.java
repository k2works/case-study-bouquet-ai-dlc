package bouquet.web;

/** 社内と得意先の入口が、同じ意味で使う経路（文字列だけ）。 */
public final class Paths {
  /** 見た目のファイル。個人情報を持たない。 */
  public static final String ASSETS = "/assets/";

  /** 動いているかの確かめ。 */
  public static final String LIVE = "/health/live";

  /** 受け付けられるかの確かめ。 */
  public static final String READY = "/health/ready";

  private Paths() {}
}
