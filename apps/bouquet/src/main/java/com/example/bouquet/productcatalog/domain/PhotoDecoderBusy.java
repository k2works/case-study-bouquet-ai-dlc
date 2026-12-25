package com.example.bouquet.productcatalog.domain;

/** 読み解きの席が空かなかった（SC7）。写真の誤りではないので、{@link PhotoCheck} は受け止めずに出す。 */
public final class PhotoDecoderBusy extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /** 席を待ちきれなかった。 */
  public PhotoDecoderBusy() {
    super("写真を読み解く席が空きませんでした");
  }
}
