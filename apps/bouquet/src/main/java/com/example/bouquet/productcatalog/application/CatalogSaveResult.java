package com.example.bouquet.productcatalog.application;

import com.example.bouquet.shared.FieldError;
import java.util.List;

/**
 * 花材と花束の登録の答え（CT3）。
 *
 * @param <T> 登録したものの型
 */
public sealed interface CatalogSaveResult<T> {

  /** 登録した。 */
  record Saved<T>(T item) implements CatalogSaveResult<T> {}

  /** 欠けている欄があり、登録していない。 */
  record InvalidInput<T>(List<FieldError> errors) implements CatalogSaveResult<T> {}
}
