package com.bouquet.shared;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** デモのログインの値を確かめます。パスワードはソースに書かず、起動のたびに作ります。 */
@Tag("u9")
class DemoLoginTest {

  @Test
  void ログイン名は決まった架空のアドレスで_パスワードは使える長さである() {
    DemoLogin login = new DemoLogin();

    assertThat(login.email()).isEqualTo("demo@example.com");
    assertThat(login.password())
        .hasSizeBetween(Limits.PASSWORD_MIN_LENGTH, Limits.PASSWORD_MAX_LENGTH);
  }

  @Test
  void パスワードは起動のたびに変わる() {
    assertThat(new DemoLogin().password()).isNotEqualTo(new DemoLogin().password());
  }

  @Test
  void 文字にしても_パスワードを見せない() {
    DemoLogin login = new DemoLogin();

    assertThat(login.toString()).doesNotContain(login.password());
  }
}
