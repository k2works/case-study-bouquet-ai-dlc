package com.example.bouquet.staffui;

import java.time.OffsetDateTime;
import java.util.concurrent.atomic.AtomicBoolean;

/** 預かった写真の入れ物。試験が {@link #BROKEN} を立てている間は、預けるところで故障する。 */
public final class BreakablePendingPhotos extends PendingPhotos {

  /** 立てている間は、預けると故障する。 */
  public static final AtomicBoolean BROKEN = new AtomicBoolean();

  @Override
  synchronized String hold(
      String sessionId, String loginName, Held.Content content, OffsetDateTime now) {
    if (BROKEN.get()) {
      throw new IllegalStateException("試験で起こした故障");
    }
    return super.hold(sessionId, loginName, content, now);
  }

  /** 預かっている枚数。ほかのまとまりの試験から読む。 */
  public int count() {
    return size();
  }
}
