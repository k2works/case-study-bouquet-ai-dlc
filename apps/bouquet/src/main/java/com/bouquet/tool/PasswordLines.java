package com.bouquet.tool;

import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** 標準入力の、パスワードと確認のパスワードの 2 行を読み、合っているかを確かめます（BR30.3）。 */
final class PasswordLines {

  private static final String PASSWORD = "password";
  private static final String CONFIRMATION = "passwordConfirmation";

  private PasswordLines() {}

  /**
   * 読んだ結果です。誤りがあれば、パスワードは持ちません。
   *
   * @param password 一致したパスワード。受け取った側が、使い終えたら 0 で埋める
   * @param errors 誤り。ないときは空
   */
  record Entered(char[] password, List<FieldError> errors) {

    boolean isWrong() {
      return !errors.isEmpty();
    }

    @Override
    public String toString() {
      return "Entered[***]";
    }
  }

  /** 2 行を読んで比べます。1 行も読めない、2 行目がない、合わない、のどれも、何も変えない誤りにします。 */
  static Entered read(ToolInput input) {
    Optional<char[]> first = input.secretLine();
    if (first.isEmpty()) {
      return wrong(PASSWORD, FieldReason.EMPTY);
    }
    Optional<char[]> second = input.secretLine();
    if (second.isEmpty()) {
      Arrays.fill(first.get(), '\0');
      return wrong(CONFIRMATION, FieldReason.EMPTY);
    }
    boolean same = Arrays.equals(first.get(), second.get());
    Arrays.fill(second.get(), '\0');
    if (!same) {
      Arrays.fill(first.get(), '\0');
      return wrong(CONFIRMATION, FieldReason.FORMAT);
    }
    return new Entered(first.get(), List.of());
  }

  private static Entered wrong(String field, FieldReason reason) {
    return new Entered(new char[0], List.of(new FieldError(field, reason)));
  }
}
