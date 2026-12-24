package bouquet.catalog;

/** 商品の行の押さえ方（K4 の lockProduct。U5 が足した）。 */
public enum LockMode {
  /** 読む間だけ、ほかの人に変えられないようにする。使われた印がある商品の確かめ。 */
  SHARED,
  /** 変えるために押さえる。まだ使われていない商品の初めての確定、U2 の商品の変更。 */
  UPDATE
}
