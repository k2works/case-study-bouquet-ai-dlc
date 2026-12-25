package com.example.bouquet.productcatalog.domain;

import java.util.Optional;
import java.util.zip.CRC32;

/** PNG の頭の部分と、区切りの並びを確かめる（PD14 の 3 と 4）。 */
final class PngPhoto {

  /** 署名の 8 バイトのあと。 */
  private static final int FIRST_CHUNK = 8;

  /** 区切りの長さ、種類、確かめの値で 12 バイト。 */
  private static final int CHUNK_FRAME = 12;

  private static final int HEADER_LENGTH = 13;

  private PngPhoto() {}

  /** 最初の IHDR の区切りから幅と高さを読む。 */
  static Optional<PhotoDimensions> dimensions(byte[] bytes) {
    if (!PhotoBytes.fits(bytes, FIRST_CHUNK, CHUNK_FRAME + HEADER_LENGTH)
        || PhotoBytes.bigEndian32(bytes, FIRST_CHUNK) != HEADER_LENGTH
        || !PhotoBytes.startsWith(bytes, FIRST_CHUNK + 4, PhotoBytes.ascii("IHDR"))) {
      return Optional.empty();
    }
    return Optional.of(
        new PhotoDimensions(
            PhotoBytes.bigEndian32(bytes, FIRST_CHUNK + 8),
            PhotoBytes.bigEndian32(bytes, FIRST_CHUNK + 12)));
  }

  /** すべての区切りの CRC が合い、画素の区切りがあり、終わりの区切りでちょうど終わるか。 */
  static boolean wellFormed(byte[] bytes) {
    int offset = FIRST_CHUNK;
    boolean pixels = false;
    while (PhotoBytes.fits(bytes, offset, CHUNK_FRAME)) {
      long length = PhotoBytes.bigEndian32(bytes, offset);
      if (!PhotoBytes.fits(bytes, offset, CHUNK_FRAME + length) || !crcMatches(bytes, offset)) {
        return false;
      }
      int end = offset + CHUNK_FRAME + (int) length;
      if (isType(bytes, offset, "IEND")) {
        return pixels && end == bytes.length;
      }
      pixels |= isType(bytes, offset, "IDAT");
      offset = end;
    }
    return false;
  }

  private static boolean crcMatches(byte[] bytes, int offset) {
    int length = (int) PhotoBytes.bigEndian32(bytes, offset);
    CRC32 crc = new CRC32();
    crc.update(bytes, offset + 4, 4 + length);
    return crc.getValue() == PhotoBytes.bigEndian32(bytes, offset + 8 + length);
  }

  private static boolean isType(byte[] bytes, int offset, String type) {
    return PhotoBytes.startsWith(bytes, offset + 4, PhotoBytes.ascii(type));
  }
}
