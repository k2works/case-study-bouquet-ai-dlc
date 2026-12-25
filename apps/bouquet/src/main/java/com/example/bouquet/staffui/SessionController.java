package com.example.bouquet.staffui;

import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.staffaccess.application.ExpiryCheck;
import com.example.bouquet.staffaccess.application.StaffAccess;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** 知らせの窓の「続けて使う」と、画面の時計の延ばさない確かめ（BR34.4、BR34.8、SD37、SD38）。 */
@Controller
class SessionController {

  private final StaffAccess staffAccess;
  private final StaffCookies cookies;
  private final PendingPhotos pendingPhotos;
  private final JapanClock clock;

  SessionController(
      StaffAccess staffAccess,
      StaffCookies cookies,
      PendingPhotos pendingPhotos,
      JapanClock clock) {
    this.staffAccess = staffAccess;
    this.cookies = cookies;
    this.pendingPhotos = pendingPhotos;
    this.clock = clock;
  }

  /** 入り口を通ったので、もう延びている。答えは本文のない 204 で、残りの時間は入り口が見出しに付ける。 */
  @GetMapping(StaffAddresses.SESSION)
  ResponseEntity<Void> continueSession() {
    return ResponseEntity.noContent().build();
  }

  /** 延ばさずに、ログイン中かと残りの時間だけを答える。名前、印、画面の内容は入れない。終わっていて印が届いていれば、クッキーを消し、預かった写真を捨てる（BR34.10、RD47）。 */
  @GetMapping(StaffAddresses.SESSION_EXPIRY)
  ResponseEntity<String> checkExpiry(HttpServletRequest request, HttpServletResponse response) {
    String sessionId = cookies.sessionId(request);
    ExpiryCheck check = staffAccess.checkExpiry(sessionId, clock.now());
    String body =
        switch (check) {
          case ExpiryCheck.Active active ->
              "{\"state\":\"active\",\"remainingMillis\":" + active.remaining().toMillis() + "}";
          case ExpiryCheck.Ended _ -> "{\"state\":\"ended\"}";
          case ExpiryCheck.NotLoggedIn _ -> "{\"state\":\"notLoggedIn\"}";
        };
    if (!(check instanceof ExpiryCheck.Active) && sessionId != null) {
      cookies.end(request, response);
      pendingPhotos.drop(sessionId);
    }
    return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(body);
  }
}
