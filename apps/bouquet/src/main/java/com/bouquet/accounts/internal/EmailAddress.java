package com.bouquet.accounts.internal;

import com.bouquet.shared.InputCheck;
import java.util.Locale;
import java.util.regex.Pattern;

/** メールアドレスのそろえ方です（BR2.2）。 */
final class EmailAddress {

  /** 空白と @ のほかの、見える英数字と記号が、@ の前後に 1 文字以上あること。 */
  private static final Pattern SHAPE =
      Pattern.compile("[\\x21-\\x3f\\x41-\\x7e]+@[\\x21-\\x3f\\x41-\\x7e]+");

  private EmailAddress() {}

  /** 前後の空白を除き、小文字にそろえます。 */
  static String normalize(String value) {
    return InputCheck.strip(value).toLowerCase(Locale.ROOT);
  }

  static boolean hasShape(String normalized) {
    return SHAPE.matcher(normalized).matches();
  }
}
