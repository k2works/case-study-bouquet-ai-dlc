package com.example.bouquet.staffaccess.application;

import com.example.bouquet.shared.FieldError;
import java.util.List;

/** パスワードの再設定と利用の停止の答え（CT9、BR36.2、BR36.3）。 */
public sealed interface StaffChangeResult {

  /**
   * 変えた。
   *
   * @param active 変えたあとも利用中か。再設定した人が利用を止めた人なら偽
   */
  record Done(boolean active) implements StaffChangeResult {}

  /** その名前のスタッフがいない。何も変えていない。 */
  record NotFound() implements StaffChangeResult {}

  /** 入力に誤りがあり、何も変えていない。 */
  record InvalidInput(List<FieldError> errors) implements StaffChangeResult {}
}
