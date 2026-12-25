package com.example.bouquet.productcatalog.application;

import com.example.bouquet.shared.FieldError;
import java.util.List;

/**
 * 花材と花束の登録と変更の答え（CT3）。
 *
 * @param <T> 保存したものの型
 */
public sealed interface CatalogSaveResult<T> {

  /** 保存した。 */
  record Saved<T>(T item) implements CatalogSaveResult<T> {}

  /** 入力に誤りがあり、保存していない。 */
  record InvalidInput<T>(List<FieldError> errors) implements CatalogSaveResult<T> {

    /** 並びを写して持つ。 */
    public InvalidInput {
      errors = List.copyOf(errors);
    }
  }

  /** 開いたあとに、ほかの人が先に変えていた（U3）。今の内容を返す。 */
  record Conflict<T>(T current) implements CatalogSaveResult<T> {}

  /** 先に消されていた（U3）。 */
  record NotFound<T>() implements CatalogSaveResult<T> {}

  /** 混み合っていて、何も保存していない（U3。SC7、RD23）。 */
  record Busy<T>(BusyReason reason) implements CatalogSaveResult<T> {}

  /** 混み合っていた理由。 */
  enum BusyReason {
    /** 写真を読み解く席が空かなかった。 */
    PHOTO,
    /** 行を押さえる待ちが、締め切りを過ぎた。 */
    ROW
  }
}
