package com.example.bouquet.staffui;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

/** 写真のファイルの名前を、頭のパーセントの形から戻す（BR20.8）。名前は誤りの文と預かりの表示だけに使い、記録には出さない（SD21）。 */
final class PhotoNames {

  /** 名前の頭がない、読めないときの名前。 */
  static final String UNNAMED = "選んだファイル";

  /** 名前の文字数の上限。長ければ後ろを切る。 */
  static final int LIMIT = 255;

  private PhotoNames() {}

  /** UTF-8 のパーセントの形から戻す。戻せなければ「選んだファイル」。 */
  static String decode(String header) {
    if (header == null || header.isBlank()) {
      return UNNAMED;
    }
    try {
      String name =
          StandardCharsets.UTF_8
              .newDecoder()
              .onMalformedInput(CodingErrorAction.REPORT)
              .onUnmappableCharacter(CodingErrorAction.REPORT)
              .decode(ByteBuffer.wrap(percentDecoded(header)))
              .toString()
              .strip();
      return name.isEmpty() ? UNNAMED : cut(name);
    } catch (CharacterCodingException | IllegalArgumentException unreadable) {
      return UNNAMED;
    }
  }

  private static byte[] percentDecoded(String text) {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    int index = 0;
    while (index < text.length()) {
      char letter = text.charAt(index);
      if (letter == '%') {
        if (index + 3 > text.length()) {
          throw new IllegalArgumentException("パーセントの形が途中で切れている");
        }
        bytes.write(HexFormat.fromHexDigits(text, index + 1, index + 3));
        index += 3;
      } else if (letter < 0x80) {
        bytes.write(letter);
        index++;
      } else {
        // 頭には ASCII だけが届く決まり。それ以外は読めないものとする
        throw new IllegalArgumentException("ASCII でない文字");
      }
    }
    return bytes.toByteArray();
  }

  private static String cut(String name) {
    return name.codePointCount(0, name.length()) <= LIMIT
        ? name
        : name.substring(0, name.offsetByCodePoints(0, LIMIT));
  }
}
