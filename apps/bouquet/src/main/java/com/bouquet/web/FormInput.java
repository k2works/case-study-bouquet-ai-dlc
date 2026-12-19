package com.bouquet.web;

import java.util.List;
import java.util.Map;
import org.springframework.util.CollectionUtils;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/** 画面から送られた入力です。送られた文字のまま持ち、画面に戻すときにも使います。 */
public final class FormInput {

  private final MultiValueMap<String, String> values;

  private FormInput(MultiValueMap<String, String> values) {
    this.values = CollectionUtils.unmodifiableMultiValueMap(values);
  }

  public static FormInput of(MultiValueMap<String, String> values) {
    return new FormInput(values);
  }

  /** 何も入っていない入力です。 */
  public static FormInput empty() {
    return new FormInput(new LinkedMultiValueMap<>(Map.of()));
  }

  /** 最初の値です。送られていなければ、空の文字です。 */
  public String get(String name) {
    String value = values.getFirst(name);
    return value == null ? "" : value;
  }

  /** 同じ名前の値のすべてです。 */
  public List<String> all(String name) {
    return values.getOrDefault(name, List.of());
  }

  /** ログに出ないように、文字にしても中身を見せません（BR1.4）。 */
  @Override
  public String toString() {
    return "FormInput[***]";
  }
}
