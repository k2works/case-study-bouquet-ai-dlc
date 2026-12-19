package com.example.bouquet.staffaccess.application;

import com.example.bouquet.shared.FieldError;
import java.util.List;

/** スタッフの登録の答え（CT9）。 */
public sealed interface RegistrationResult {

  /** 登録した。 */
  record Registered() implements RegistrationResult {}

  /** 入力に誤りがあり、登録していない。 */
  record InvalidInput(List<FieldError> errors) implements RegistrationResult {}
}
