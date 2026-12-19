package com.example.bouquet.productcatalog.application;

import java.util.List;

/** 決まった形に合わない値が届いたので、何も保存しなかった（BR1.4）。届いた値は持たない。 */
public final class MalformedInput extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final String[] fields;

  MalformedInput(List<String> fields) {
    super("形に合わない欄: " + fields);
    this.fields = fields.toArray(String[]::new);
  }

  /** 形に合わなかった欄の名前。 */
  public List<String> fields() {
    return List.of(fields);
  }
}
