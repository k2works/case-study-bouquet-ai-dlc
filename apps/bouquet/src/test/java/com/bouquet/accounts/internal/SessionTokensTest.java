package com.bouquet.accounts.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.shared.SessionToken;
import java.util.Base64;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** ログインの番号の作り方と、保存する値を確かめます（NFR4.4）。 */
@Tag("u1")
class SessionTokensTest {

  private final SessionTokens tokens = new SessionTokens();

  @Test
  void 番号は_256_ビットで_毎回違う() {
    SessionToken token = tokens.issue();

    assertThat(Base64.getUrlDecoder().decode(token.value())).hasSize(32);
    assertThat(IntStream.range(0, 100).mapToObj(i -> tokens.issue()).distinct()).hasSize(100);
  }

  @Test
  void 保存するのは_番号の_SHA_256_の値である() {
    assertThat(SessionTokens.idOf(new SessionToken("abc")))
        .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
  }
}
