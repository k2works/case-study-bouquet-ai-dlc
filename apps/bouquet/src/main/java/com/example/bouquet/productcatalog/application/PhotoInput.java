package com.example.bouquet.productcatalog.application;

import java.util.Arrays;
import java.util.Objects;

/**
 * 花束の保存のときの写真の扱い（CT3 の PhotoInput）。画面は、写真の欄の最後の操作だけを送る（BR20.4）。
 *
 * @param change そのまま、取り替える、除く
 * @param bytes 取り替える写真のバイト。預かりがなければ null
 * @param description 写真の説明。そのままで null なら、今の説明も変えない
 * @param screenUnreadable 画面の確かめで読めなかった印（BR20.2）
 */
public record PhotoInput(
    Change change, byte[] bytes, String description, boolean screenUnreadable) {

  /** 写真の扱い。 */
  public enum Change {
    /** 今の写真をそのまま残す。説明だけは直せる。 */
    KEEP,
    /** 新しい写真に取り替える。 */
    REPLACE,
    /** 写真と説明を除く。 */
    REMOVE
  }

  /** 扱いを空にしない。取り替えるときは、説明を空にしない。 */
  public PhotoInput {
    Objects.requireNonNull(change);
    if (change == Change.REPLACE && description == null) {
      description = "";
    }
  }

  /** 今の写真をそのまま残す。説明も変えない。 */
  public static PhotoInput keep() {
    return new PhotoInput(Change.KEEP, null, null, false);
  }

  /** 今の写真をそのまま残し、説明だけを直す。 */
  public static PhotoInput keep(String description) {
    return new PhotoInput(Change.KEEP, null, description, false);
  }

  /** 新しい写真に取り替える。預かりがなければ bytes は null。 */
  public static PhotoInput replace(byte[] bytes, String description, boolean screenUnreadable) {
    return new PhotoInput(Change.REPLACE, bytes, description, screenUnreadable);
  }

  /** 写真と説明を除く。 */
  public static PhotoInput remove() {
    return new PhotoInput(Change.REMOVE, null, null, false);
  }

  /** 中身のない取り替え。預かりが切れたか、押し直しで届いたもの。 */
  boolean replacesWithoutBytes() {
    return change == Change.REPLACE && bytes == null;
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof PhotoInput input
        && change == input.change
        && Arrays.equals(bytes, input.bytes)
        && Objects.equals(description, input.description)
        && screenUnreadable == input.screenUnreadable;
  }

  @Override
  public int hashCode() {
    return Objects.hash(change, Arrays.hashCode(bytes), description, screenUnreadable);
  }

  @Override
  public String toString() {
    // 写真のバイトと説明は、記録に出さない（SD21）
    return "PhotoInput[" + change + "]";
  }
}
