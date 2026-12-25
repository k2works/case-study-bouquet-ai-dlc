package com.example.bouquet.staffui;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.productcatalog.application.PhotoCheckAnswer;
import com.example.bouquet.staffui.PendingPhotos.Held;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u3")
@DisplayName("預かった写真の入れ物（SC9）")
class PendingPhotosTest {

  // 0 時をまたぐ時刻を使う（RD31）
  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-19T23:50:00+09:00");
  private static final PhotoCheckAnswer OK = new PhotoCheckAnswer.Ok("jpeg", 640, 480);
  private static final byte[] PHOTO = {1, 2, 3};

  private final PendingPhotos photos = new PendingPhotos();

  private String hold(String sessionId, String loginName, OffsetDateTime at) {
    return photos.hold(sessionId, loginName, new Held.Content(PHOTO, OK, "hana.jpg", false), at);
  }

  @Test
  @DisplayName("預けた写真は、預けたログイン中の状態からだけ、番号で取り出せる")
  void findsOnlyFromSameSession() {
    String pendingId = hold("session-a", "staff-a", NOW);

    assertThat(photos.find("session-a", pendingId, NOW))
        .hasValueSatisfying(held -> {
          assertThat(held.content().bytes()).containsExactly(PHOTO);
          assertThat(held.content().answer()).isEqualTo(OK);
          assertThat(held.content().fileName()).isEqualTo("hana.jpg");
        });
    assertThat(photos.find("session-b", pendingId, NOW)).isEmpty();
    assertThat(photos.find("session-a", "0".repeat(32), NOW)).isEmpty();
  }

  @Test
  @DisplayName("同じ状態で預け直すと、前の 1 枚と入れ替わる")
  void replacesPreviousPhoto() {
    String first = hold("session-a", "staff-a", NOW);
    String second = hold("session-a", "staff-a", NOW);

    assertThat(photos.find("session-a", first, NOW)).isEmpty();
    assertThat(photos.find("session-a", second, NOW)).isPresent();
    assertThat(photos.size()).isEqualTo(1);
  }

  @Test
  @DisplayName("だれかが預けると、受け取ってから 30 分を過ぎた分が捨てられる。29 分なら残る（RD31）")
  void dropsPhotosOlderThanThirtyMinutes() {
    String old = hold("session-a", "staff-a", NOW.minusMinutes(31));
    String recent = hold("session-b", "staff-b", NOW.minusMinutes(29));

    hold("session-c", "staff-c", NOW);

    assertThat(photos.find("session-a", old, NOW)).isEmpty();
    assertThat(photos.find("session-b", recent, NOW)).isPresent();
    assertThat(photos.size()).isEqualTo(2);
  }

  @Test
  @DisplayName("受け取ってから 30 分を過ぎた写真は、掃除の前でも取り出せない")
  void refusesExpiredPhotoBeforeCleaning() {
    String pendingId = hold("session-a", "staff-a", NOW);

    assertThat(photos.find("session-a", pendingId, NOW.plusMinutes(29))).isPresent();
    assertThat(photos.find("session-a", pendingId, NOW.plusMinutes(31))).isEmpty();
  }

  @Test
  @DisplayName("保存できたときとログアウトでは、その状態の 1 枚を捨てる")
  void dropsPhotoOfSession() {
    String pendingId = hold("session-a", "staff-a", NOW);
    String other = hold("session-b", "staff-b", NOW);

    photos.drop("session-a");

    assertThat(photos.find("session-a", pendingId, NOW)).isEmpty();
    assertThat(photos.find("session-b", other, NOW)).isPresent();
  }

  @Test
  @DisplayName("同じスタッフがログインすると、そのスタッフのほかの状態の分をすべて捨てる")
  void dropsPhotosOfStaff() {
    String first = hold("session-a", "staff-a", NOW);
    String second = hold("session-b", "staff-a", NOW);
    String other = hold("session-c", "staff-b", NOW);

    photos.dropStaff("staff-a");

    assertThat(photos.find("session-a", first, NOW)).isEmpty();
    assertThat(photos.find("session-b", second, NOW)).isEmpty();
    assertThat(photos.find("session-c", other, NOW)).isPresent();
  }

  @Test
  @DisplayName("預かりの番号は、128 ビットの乱数から作った 32 文字で、毎回違う")
  void makesUnguessableIds() {
    Set<String> ids = new HashSet<>();
    for (int i = 0; i < 100; i++) {
      ids.add(hold("session-" + i, "staff", NOW));
    }

    assertThat(ids).hasSize(100).allMatch(id -> id.matches("[0-9a-f]{32}"));
    assertThat(PendingPhotos.isWellFormed(ids.iterator().next())).isTrue();
    assertThat(PendingPhotos.isWellFormed("../secret")).isFalse();
    assertThat(PendingPhotos.isWellFormed(null)).isFalse();
  }

  @Test
  @DisplayName("記録や画面に、写真のバイトとファイルの名前を出さない（SD21）")
  void hidesContentInText() {
    Held.Content content = new Held.Content(PHOTO, OK, "見本 花子の写真.jpg", false);

    assertThat(content.toString()).doesNotContain("見本", "花子");
  }
}
