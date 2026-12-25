package com.example.bouquet.staffui;

import org.springframework.stereotype.Component;

/** ログイン中の状態が終わったことを受け取る、staffui の公開の入り口（RD47、BR34.2）。入り口と延ばさない確かめが、印が届いた要求で、終わった状態を知らせる。 */
@Component
public class EndedSessions {

  private final PendingPhotos pendingPhotos;

  EndedSessions(PendingPhotos pendingPhotos) {
    this.pendingPhotos = pendingPhotos;
  }

  /** 終わった状態で預かった写真を捨てる。メモリーの中のことなので、失敗しない。 */
  public void forget(String sessionId) {
    pendingPhotos.drop(sessionId);
  }
}
