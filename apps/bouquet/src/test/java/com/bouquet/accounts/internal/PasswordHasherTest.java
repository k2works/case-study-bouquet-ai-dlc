package com.bouquet.accounts.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

/** パスワードの保存と照合を確かめます（BR2.3、NFR4.1、NFR4.3）。 */
@Tag("u1")
class PasswordHasherTest {

  private static final String PASSWORD = "rei-no-aikotoba";

  private final CountingEncoder encoder = new CountingEncoder(PasswordHasher.argon2id());
  private final PasswordHasher hasher = new PasswordHasher(encoder);

  @Test
  void 決めた強さの_Argon2id_で_1_件ごとに違う値にする() {
    String first = hasher.hash(PASSWORD);
    String second = hasher.hash(PASSWORD);

    assertThat(first).startsWith("$argon2id$v=19$m=19456,t=2,p=1$").doesNotContain(PASSWORD);
    assertThat(first).isNotEqualTo(second);
    assertThat(hasher.matches(PASSWORD, first)).isTrue();
    assertThat(hasher.matches(PASSWORD, second)).isTrue();
  }

  @Test
  void 違うパスワードと_前後の空白が違うパスワードは合わない() {
    String stored = hasher.hash(PASSWORD);

    assertThat(hasher.matches("chigau-aikotoba", stored)).isFalse();
    assertThat(hasher.matches(PASSWORD + " ", stored)).isFalse();
  }

  @Test
  void アカウントがなくても_あるときと同じく_1_回だけ計算する() {
    String stored = hasher.hash(PASSWORD);
    encoder.comparisons.set(0);

    assertThat(hasher.matches("chigau-aikotoba", stored)).isFalse();
    assertThat(encoder.comparisons).hasValue(1);

    assertThat(hasher.matchesNobody(PASSWORD)).isFalse();
    assertThat(encoder.comparisons).hasValue(2);
  }

  /** 照合の計算の回数を数えます。 */
  private static final class CountingEncoder implements PasswordEncoder {

    private final PasswordEncoder target;
    private final AtomicInteger comparisons = new AtomicInteger();

    CountingEncoder(PasswordEncoder target) {
      this.target = target;
    }

    @Override
    public String encode(CharSequence rawPassword) {
      return target.encode(rawPassword);
    }

    @Override
    public boolean matches(CharSequence rawPassword, String encodedPassword) {
      comparisons.incrementAndGet();
      return target.matches(rawPassword, encodedPassword);
    }
  }
}
