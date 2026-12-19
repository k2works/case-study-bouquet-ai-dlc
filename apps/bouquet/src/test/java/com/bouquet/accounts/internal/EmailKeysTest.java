package com.bouquet.accounts.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.bouquet.shared.SetupException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** 失敗の記録に使う値の作り方と、鍵の設定の確かめを調べます（NFR4.10、NFR4.11）。 */
@Tag("u2")
class EmailKeysTest {

  private final EmailKeys keys = keysWith(randomKey(32));

  @Test
  void 大文字と前後の空白だけが違うアドレスは_同じ値になる() {
    assertThat(keys.keyOf(" Taro@Example.com　")).isEqualTo(keys.keyOf("taro@example.com"));
    assertThat(keys.keyOf("jiro@example.com")).isNotEqualTo(keys.keyOf("taro@example.com"));
  }

  @Test
  void 元のアドレスを含まない_16_進の_64_文字になる() {
    assertThat(keys.keyOf("taro@example.com")).matches("[0-9a-f]{64}");
  }

  @Test
  void 決まった鍵では_HMAC_SHA_256_の値になる() {
    // 比べる値は、ほかの道具（openssl）で同じ計算をしたものです
    String key =
        Base64.getEncoder()
            .encodeToString("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

    assertThat(keysWith(key).keyOf("taro@example.com"))
        .isEqualTo("7bb600cae895c99bef1e8cbedd75bdd049c209a3a26d79cc3405a9b60d3bd13e");
  }

  @Test
  void 鍵が違えば_値も変わる() {
    assertThat(keysWith(randomKey(32)).keyOf("taro@example.com"))
        .isNotEqualTo(keys.keyOf("taro@example.com"));
  }

  @Test
  void 鍵がないか_短いか_読めないときは_名前と直し方だけを出して止まる() {
    String shortKey = randomKey(31);
    String unreadable = "yomenai kagi " + randomKey(32);

    for (String bad : new String[] {null, "", shortKey, unreadable}) {
      Throwable failure = catchThrowable(() -> keysWith(bad));

      assertThat(failure).isInstanceOf(SetupException.class).hasNoCause();
      assertThat(bad != null && !bad.isEmpty() && failure.getMessage().contains(bad))
          .as("値が出てしまう")
          .isFalse();
      assertThat(failure)
          .hasMessageContainingAll("BOUQUET_LOGIN_FAILURE_KEY", "手元では `setupDev` をもう一度動かすと足されます");
    }
  }

  private static EmailKeys keysWith(String key) {
    MockEnvironment environment = new MockEnvironment();
    if (key != null) {
      environment.setProperty(EmailKeys.SETTING, key);
    }
    return new EmailKeys(environment);
  }

  private static String randomKey(int length) {
    byte[] bytes = new byte[length];
    new SecureRandom().nextBytes(bytes);
    return Base64.getEncoder().encodeToString(bytes);
  }
}
