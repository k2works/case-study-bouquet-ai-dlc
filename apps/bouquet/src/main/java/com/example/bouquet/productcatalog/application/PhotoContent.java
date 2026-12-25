package com.example.bouquet.productcatalog.application;

import java.util.Arrays;
import java.util.Objects;

/**
 * 登録済みの写真の中身（CT2 の getPhoto）。
 *
 * @param mediaType 返すときに宣言する種類
 * @param bytes 受け取ったままのバイト
 */
public record PhotoContent(String mediaType, byte[] bytes) {

  @Override
  public boolean equals(Object other) {
    return other instanceof PhotoContent content
        && mediaType.equals(content.mediaType)
        && Arrays.equals(bytes, content.bytes);
  }

  @Override
  public int hashCode() {
    return Objects.hash(mediaType, Arrays.hashCode(bytes));
  }

  @Override
  public String toString() {
    return "PhotoContent[" + mediaType + ", " + bytes.length + " bytes]";
  }
}
