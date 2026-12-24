package com.bouquet.tool;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;

/**
 * 標準入力を 1 行ずつ読みます（BR30.3）。パスワードは、文字の配列で読み、呼ぶ側が使い終えたら 0 で埋めます。
 *
 * <p>長すぎる行は、上限の長さで切ります。どの値の上限よりも長いので、決まりの側で長すぎると断られます。
 */
final class ToolInput {

  /** 1 行で読む文字数の上限です。パスワードの上限（128 文字）より、十分に大きい値です。 */
  private static final int LINE_LIMIT = 1_024;

  private final BufferedReader reader;

  ToolInput(InputStream source) {
    this.reader = new BufferedReader(new InputStreamReader(source, StandardCharsets.UTF_8));
  }

  /** 1 行を文字の配列で読みます。1 行も読めないときは空です。改行は含みません。 */
  Optional<char[]> secretLine() {
    char[] buffer = new char[LINE_LIMIT];
    try {
      int next = reader.read();
      if (next == -1) {
        return Optional.empty();
      }
      int length = 0;
      while (next != -1 && next != '\n') {
        if (next != '\r' && length < LINE_LIMIT) {
          buffer[length++] = (char) next;
        }
        next = reader.read();
      }
      return Optional.of(Arrays.copyOf(buffer, length));
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    } finally {
      Arrays.fill(buffer, '\0');
    }
  }

  /** 1 行を文字として読みます。氏名と電話番号のように、画面に出さなくてよい値に使います。 */
  Optional<String> line() {
    return secretLine()
        .map(chars -> {
          String text = new String(chars);
          Arrays.fill(chars, '\0');
          return text;
        });
  }
}
