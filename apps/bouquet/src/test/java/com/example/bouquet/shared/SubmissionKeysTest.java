package com.example.bouquet.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** 送り直しを見分ける印を作り、形を確かめる部品（SD44、TSD-15）。得意先の画面とスタッフの画面が使う。 */
@Tag("u8")
@DisplayName("送り直しを見分ける印")
class SubmissionKeysTest {

  private final SubmissionKeys keys = new SubmissionKeys();

  @Test
  @DisplayName("作った印は 16 進の小文字 32 桁で、1,000 回作っても重ならない（NFR7.36）")
  void createsUniqueKeys() {
    Set<String> created = new HashSet<>();
    IntStream.range(0, 1_000).forEach(i -> created.add(keys.create()));

    assertThat(created).hasSize(1_000).allMatch(key -> key.matches("[0-9a-f]{32}"));
  }

  @Test
  @DisplayName("作った印は、形に合う（BR39.2）")
  void acceptsCreatedKey() {
    assertThat(SubmissionKeys.isWellFormed(keys.create())).isTrue();
  }

  @ParameterizedTest
  @EmptySource
  @ValueSource(
      strings = {
        "0123456789abcdef0123456789abcde",
        "0123456789abcdef0123456789abcdef0",
        "0123456789ABCDEF0123456789ABCDEF",
        "0123456789abcdef0123456789abcdeg",
        " 0123456789abcdef0123456789abcdef",
        "0123456789abcdef0123456789abcdef ",
        "0123456789abcdef0123456789abcdef\n"
      })
  @DisplayName("空、31 桁、33 桁、大文字、16 進でない文字、前後の空白、改行のある値を断る（BR39.2、NFR7.36）")
  void refusesOtherShapes(String key) {
    assertThat(SubmissionKeys.isWellFormed(key)).isFalse();
  }
}
