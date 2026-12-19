package com.bouquet.shared;

import java.util.function.Supplier;

/** 段に分けた入口の中で、1 つの段を、短い 1 つの保存のまとまりとして動かします。段と段の間は、データベースの接続を持ちません。 */
@FunctionalInterface
public interface EntranceSteps {

  /** 段を動かし、終わったらすぐに保存します。例外のときだけ、この段を取り消します。 */
  <T> T save(Supplier<T> step);
}
