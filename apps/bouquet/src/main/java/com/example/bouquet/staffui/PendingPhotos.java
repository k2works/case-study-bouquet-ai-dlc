package com.example.bouquet.staffui;

import com.example.bouquet.productcatalog.application.PhotoCheckAnswer;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * 預かった写真の入れ物（SC9、BR20.5）。ログイン中の状態ごとに 1 枚だけを、アプリのメモリーの中だけに持つ。
 *
 * <p>起動し直すと、すべて消える（RD28）。
 */
@Component
class PendingPhotos {

  /** 受け取ってから捨てるまでの時間。 */
  static final Duration KEPT_FOR = Duration.ofMinutes(30);

  private static final Pattern ID = Pattern.compile("[0-9a-f]{32}");
  private static final int ID_BYTES = 16;

  private final SecureRandom random = new SecureRandom();
  private final Map<String, Held> bySession = new HashMap<>();

  /**
   * 預かった 1 枚。
   *
   * @param pendingId 預かりの番号
   * @param loginName 預けたスタッフ
   * @param content 写真と確かめの結果
   * @param receivedAt 受け取った日時
   */
  record Held(String pendingId, String loginName, Content content, OffsetDateTime receivedAt) {

    /**
     * 写真と確かめの結果。
     *
     * @param bytes 受け取ったバイト
     * @param answer 確かめの結果
     * @param fileName 誤りの文に使うファイルの名前
     * @param screenUnreadable 画面で読めなかった印
     */
    record Content(
        byte[] bytes, PhotoCheckAnswer answer, String fileName, boolean screenUnreadable) {

      /** 使える写真か。画面で読めなかったものは、受け取る側で読めても使わない（BR20.2）。 */
      boolean usable() {
        return answer instanceof PhotoCheckAnswer.Ok && !screenUnreadable;
      }

      @Override
      public String toString() {
        // 写真のバイトとファイルの名前は、記録に出さない（SD21）
        return "Content[" + bytes.length + " bytes]";
      }
    }

    @Override
    public String toString() {
      return "Held[" + content + "]";
    }
  }

  /** 預ける。同じ状態の前の 1 枚と入れ替え、受け取ってから 30 分を過ぎた分を捨てる。預かりの番号を返す。 */
  synchronized String hold(
      String sessionId, String loginName, Held.Content content, OffsetDateTime now) {
    byte[] bytes = new byte[ID_BYTES];
    random.nextBytes(bytes);
    String pendingId = HexFormat.of().formatHex(bytes);
    bySession.put(sessionId, new Held(pendingId, loginName, content, now));
    bySession.values().removeIf(held -> expired(held, now));
    return pendingId;
  }

  /** 預けた状態からだけ、番号で取り出す。受け取ってから 30 分を過ぎたものは、ないものとする。 */
  synchronized Optional<Held> find(String sessionId, String pendingId, OffsetDateTime now) {
    return Optional.ofNullable(bySession.get(sessionId))
        .filter(held -> held.pendingId().equals(pendingId))
        .filter(held -> !expired(held, now));
  }

  /** その状態の 1 枚を捨てる。保存できたときとログアウトで使う。 */
  synchronized void drop(String sessionId) {
    bySession.remove(sessionId);
  }

  /** そのスタッフの分を、すべて捨てる。ログインのときに使う。 */
  synchronized void dropStaff(String loginName) {
    bySession.values().removeIf(held -> held.loginName().equals(loginName));
  }

  /** 預かっている枚数。 */
  synchronized int size() {
    return bySession.size();
  }

  /** 番号の形が正しいか。形の違うものは、探さずに断る。 */
  static boolean isWellFormed(String pendingId) {
    return pendingId != null && ID.matcher(pendingId).matches();
  }

  private static boolean expired(Held held, OffsetDateTime now) {
    return held.receivedAt().plus(KEPT_FOR).isBefore(now);
  }
}
