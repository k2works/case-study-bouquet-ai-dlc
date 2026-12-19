package com.example.bouquet.staffaccess.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.TestPasswords;
import com.example.bouquet.shared.SecretText;
import java.util.Base64;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u1")
@DisplayName("パスワードとログイン中の印の変換")
class StaffSecretsTest {

  private final Pbkdf2PasswordHasher hasher = new Pbkdf2PasswordHasher();
  private final RandomSessionIds sessionIds = new RandomSessionIds();

  @Test
  @DisplayName("100 文字のパスワードで、最後の 1 文字だけ違っても合わない")
  void everyCharacterMatters() {
    String first99 = TestPasswords.random(99);

    String hash = hasher.hash(SecretText.of(first99 + "a"));

    assertThat(hasher.matches(SecretText.of(first99 + "a"), hash)).isTrue();
    assertThat(hasher.matches(SecretText.of(first99 + "b"), hash)).isFalse();
  }

  @Test
  @DisplayName("変換の種類と回数の印が付き、同じパスワードでも違う値になり、元の文字を含まない")
  void hashIsMarkedSaltedAndOpaque() {
    String password = TestPasswords.random(12);

    String first = hasher.hash(SecretText.of(password));
    String second = hasher.hash(SecretText.of(password));

    assertThat(first).startsWith("{pbkdf2-sha256-600000}").doesNotContain(password);
    assertThat(second).startsWith("{pbkdf2-sha256-600000}").isNotEqualTo(first);
  }

  @Test
  @DisplayName("印は 256 ビットの乱数で毎回変わり、変換した値は同じ印なら同じになる")
  void sessionIdsAreRandomAndHashed() {
    String first = sessionIds.create();

    assertThat(Base64.getUrlDecoder().decode(first)).hasSize(32);
    assertThat(sessionIds.create()).isNotEqualTo(first);
    assertThat(sessionIds.hash(first)).hasSize(64).isEqualTo(sessionIds.hash(first));
    assertThat(sessionIds.hash("abc"))
        .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
  }
}
