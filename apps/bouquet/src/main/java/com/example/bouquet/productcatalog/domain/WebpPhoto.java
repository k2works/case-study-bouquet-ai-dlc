package com.example.bouquet.productcatalog.domain;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * WebP の組み立てを確かめ、幅と高さを読む（PD14 の 3 と 4）。標準の部品に WebP を読み解くものがないため、RIFF の長さ、区切りの並び、画像の区切りの頭までを確かめる。
 */
final class WebpPhoto {

  /** RIFF の頭（RIFF、長さ、WEBP）の 12 バイトのあと。 */
  private static final int FIRST_CHUNK = 12;

  /** 区切りの種類と長さで 8 バイト。 */
  private static final int CHUNK_HEAD = 8;

  private static final Set<String> IMAGE_AFTER_EXTENDED = Set.of("VP8 ", "VP8L", "ANMF");

  private WebpPhoto() {}

  /** 組み立てが正しければ、幅と高さを返す。正しくなければ空。 */
  static Optional<PhotoDimensions> dimensions(byte[] bytes) {
    if (PhotoBytes.littleEndian32(bytes, 4) != bytes.length - 8L) {
      return Optional.empty();
    }
    return chunks(bytes).flatMap(chunks -> image(bytes, chunks));
  }

  /** 区切りの始まりの位置を並べる。区切りがファイルの終わりを超えれば空。 */
  private static Optional<List<Integer>> chunks(byte[] bytes) {
    List<Integer> offsets = new ArrayList<>();
    long offset = FIRST_CHUNK;
    while (offset < bytes.length) {
      if (!PhotoBytes.fits(bytes, offset, CHUNK_HEAD)) {
        return Optional.empty();
      }
      long size = PhotoBytes.littleEndian32(bytes, (int) offset + 4);
      long next = offset + CHUNK_HEAD + size + (size % 2);
      if (next > bytes.length) {
        return Optional.empty();
      }
      offsets.add((int) offset);
      offset = next;
    }
    return Optional.of(offsets);
  }

  private static Optional<PhotoDimensions> image(byte[] bytes, List<Integer> chunks) {
    if (chunks.isEmpty()) {
      return Optional.empty();
    }
    int first = chunks.getFirst();
    int data = first + CHUNK_HEAD;
    int size = (int) PhotoBytes.littleEndian32(bytes, first + 4);
    return switch (type(bytes, first)) {
      case "VP8 " -> lossy(bytes, data, size);
      case "VP8L" -> lossless(bytes, data, size);
      case "VP8X" -> extended(bytes, data, size, chunks);
      default -> Optional.empty();
    };
  }

  /** VP8：始まりの印 9d 01 2a のあとに、14 ビットずつの幅と高さ。 */
  private static Optional<PhotoDimensions> lossy(byte[] bytes, int data, int size) {
    if (size < 10 || !PhotoBytes.startsWith(bytes, data + 3, new byte[] {(byte) 0x9d, 1, 0x2a})) {
      return Optional.empty();
    }
    return Optional.of(
        new PhotoDimensions(
            PhotoBytes.littleEndian16(bytes, data + 6) & 0x3fff,
            PhotoBytes.littleEndian16(bytes, data + 8) & 0x3fff));
  }

  /** VP8L：印 2f のあとに、14 ビットずつの「幅 - 1」と「高さ - 1」。 */
  private static Optional<PhotoDimensions> lossless(byte[] bytes, int data, int size) {
    if (size < 5 || PhotoBytes.unsigned(bytes, data) != 0x2f) {
      return Optional.empty();
    }
    long bits = PhotoBytes.littleEndian32(bytes, data + 1);
    return Optional.of(new PhotoDimensions((bits & 0x3fff) + 1, ((bits >> 14) & 0x3fff) + 1));
  }

  /** VP8X：24 ビットずつの「幅 - 1」と「高さ - 1」。あとに画像の区切りがいる。 */
  private static Optional<PhotoDimensions> extended(
      byte[] bytes, int data, int size, List<Integer> chunks) {
    boolean hasImage =
        chunks.stream()
            .skip(1)
            .anyMatch(chunk -> IMAGE_AFTER_EXTENDED.contains(type(bytes, chunk)));
    if (size < 10 || !hasImage) {
      return Optional.empty();
    }
    return Optional.of(
        new PhotoDimensions(
            PhotoBytes.littleEndian24(bytes, data + 4) + 1L,
            PhotoBytes.littleEndian24(bytes, data + 7) + 1L));
  }

  private static String type(byte[] bytes, int chunk) {
    return new String(bytes, chunk, 4, StandardCharsets.US_ASCII);
  }
}
