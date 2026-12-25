package com.example.bouquet.productcatalog.domain;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;

/** 写真のバイトを読む小さな道具。範囲の外は読まない。 */
final class PhotoBytes {

  private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'};

  private PhotoBytes() {}

  /** 先頭の印で形式を決める（BR20.1）。ファイルの名前と、届いたときの種類は使わない。 */
  static Optional<PhotoFormat> format(byte[] bytes) {
    if (startsWith(bytes, 0, new byte[] {(byte) 0xff, (byte) 0xd8, (byte) 0xff})) {
      return Optional.of(PhotoFormat.JPEG);
    }
    if (startsWith(bytes, 0, PNG_SIGNATURE)) {
      return Optional.of(PhotoFormat.PNG);
    }
    if (startsWith(bytes, 0, ascii("RIFF")) && startsWith(bytes, 8, ascii("WEBP"))) {
      return Optional.of(PhotoFormat.WEBP);
    }
    return Optional.empty();
  }

  /** 決めた場所から、決めた並びが始まるか。 */
  static boolean startsWith(byte[] bytes, int offset, byte[] prefix) {
    return fits(bytes, offset, prefix.length)
        && Arrays.equals(bytes, offset, offset + prefix.length, prefix, 0, prefix.length);
  }

  /** 決めた場所から、決めたバイト数が範囲に入るか。 */
  static boolean fits(byte[] bytes, long offset, long length) {
    return offset >= 0 && length >= 0 && offset + length <= bytes.length;
  }

  /** 大きい桁が先の 2 バイト。 */
  static int bigEndian16(byte[] bytes, int offset) {
    return (unsigned(bytes, offset) << 8) | unsigned(bytes, offset + 1);
  }

  /** 大きい桁が先の 4 バイト。負の数にならないように long で返す。 */
  static long bigEndian32(byte[] bytes, int offset) {
    return ((long) bigEndian16(bytes, offset) << 16) | bigEndian16(bytes, offset + 2);
  }

  /** 小さい桁が先の 2 バイト。 */
  static int littleEndian16(byte[] bytes, int offset) {
    return unsigned(bytes, offset) | (unsigned(bytes, offset + 1) << 8);
  }

  /** 小さい桁が先の 3 バイト。 */
  static int littleEndian24(byte[] bytes, int offset) {
    return littleEndian16(bytes, offset) | (unsigned(bytes, offset + 2) << 16);
  }

  /** 小さい桁が先の 4 バイト。負の数にならないように long で返す。 */
  static long littleEndian32(byte[] bytes, int offset) {
    return littleEndian16(bytes, offset) | ((long) littleEndian16(bytes, offset + 2) << 16);
  }

  /** 0 から 255 の 1 バイト。 */
  static int unsigned(byte[] bytes, int offset) {
    return bytes[offset] & 0xff;
  }

  /** 英字の並び。 */
  static byte[] ascii(String text) {
    return text.getBytes(StandardCharsets.US_ASCII);
  }
}
