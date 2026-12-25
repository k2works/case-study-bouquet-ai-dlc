package com.example.bouquet.staffaccess.application;

import com.example.bouquet.staffaccess.domain.LoginFailure;
import com.example.bouquet.staffaccess.domain.StaffRegistration;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * 名前ごとの区切りと、失敗の数の入れ物（SC16、SC17、SD36）。アプリのメモリーの中だけに持ち、起動し直すと空から始まる（BR33.5）。
 *
 * <p>数を増やす書き込みと捨てる書き込みは、その名前の区切りの中で行う。区切りの外からの片付けと追い出しは、読んだ値のままのときだけ消す。
 */
@Component
class LoginFailures {

  /** 入れ物の上限（SC17）。 */
  static final int CAPACITY = 10_000;

  /** 名前ごとの鍵を待つ長さ（RD50）。 */
  private static final long LOCK_WAIT_SECONDS = 2;

  private static final String ALGORITHM = "HmacSHA256";
  private static final int SECRET_BYTES = 32;

  /** 場所を空けた結果。 */
  enum Room {
    /** 場所がある。 */
    AVAILABLE,
    /** 止めていない古い名前を捨てて、場所を空けた。 */
    EVICTED,
    /** すべてが止めている名前で、新しい名前の場所がない。 */
    FULL
  }

  private final SecretKeySpec secret;
  private final int capacity;
  private final Map<LoginNameKey, ReentrantLock> locks = new ConcurrentHashMap<>();
  private final Map<LoginNameKey, LoginFailure> failures = new ConcurrentHashMap<>();

  /** 上限 10,000 の入れ物を作る。名前の鍵の値の鍵は、ここで作り、どこにも書かない。 */
  LoginFailures() {
    this(CAPACITY);
  }

  /** 決めた上限の入れ物を作る。 */
  LoginFailures(int capacity) {
    byte[] bytes = new byte[SECRET_BYTES];
    new SecureRandom().nextBytes(bytes);
    this.secret = new SecretKeySpec(bytes, ALGORITHM);
    this.capacity = capacity;
  }

  /** ログインのときと同じ形に整えた名前から、名前の鍵の値を作る（SD36）。 */
  LoginNameKey keyOf(String loginName) {
    try {
      Mac mac = Mac.getInstance(ALGORITHM);
      mac.init(secret);
      String normalized = StaffRegistration.normalize(loginName);
      return new LoginNameKey(mac.doFinal(normalized.getBytes(StandardCharsets.UTF_8)));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Java に " + ALGORITHM + " がありません", e);
    }
  }

  /** 今の数。 */
  Optional<LoginFailure> current(LoginNameKey key) {
    return Optional.ofNullable(failures.get(key));
  }

  /** その名前を止めているか。 */
  boolean suspends(LoginNameKey key, OffsetDateTime now) {
    return current(key).filter(failure -> failure.suspends(now)).isPresent();
  }

  /**
   * 名前ごとの区切りの中で work を行う。同じ名前の区切りは同時に 1 つだけ動き、ほかの名前は待たない（SC16）。
   *
   * @throws LoginBusyException 2 秒のうちに区切りに入れなかったとき
   */
  <T> T withinLock(LoginNameKey key, Supplier<T> work) {
    while (true) {
      ReentrantLock lock = locks.computeIfAbsent(key, _ -> new ReentrantLock());
      acquire(lock);
      try {
        // 片付けで捨てた鍵を使わない。捨てられていれば、新しい鍵で取り直す
        if (locks.get(key) == lock) {
          return work.get();
        }
      } finally {
        lock.unlock();
      }
    }
  }

  /** 区切りの中で 1 回数え、新しい値を返す。15 分を過ぎた数は、1 回目から数え直す（BR33.2、BR33.5）。 */
  LoginFailure count(LoginNameKey key, OffsetDateTime now) {
    LoginFailure counted =
        current(key)
            .filter(failure -> !failure.expired(now))
            .map(failure -> failure.next(now))
            .orElseGet(() -> LoginFailure.first(now));
    failures.put(key, counted);
    return counted;
  }

  /** 区切りの中で、その名前の数を捨てる。 */
  void clear(LoginNameKey key) {
    failures.remove(key);
  }

  /** 15 分を過ぎた数と、数のない使っていない鍵を捨てる。ログインの試みのたびに、区切りに入る前に呼ぶ。 */
  void sweep(OffsetDateTime now) {
    removeRead(expiredEntries(now));
    locks.forEach(this::dropIfIdle);
  }

  /** 15 分を過ぎた数を読む。 */
  List<Map.Entry<LoginNameKey, LoginFailure>> expiredEntries(OffsetDateTime now) {
    return failures.entrySet().stream()
        .filter(entry -> entry.getValue().expired(now))
        .map(entry -> Map.entry(entry.getKey(), entry.getValue()))
        .toList();
  }

  /** 読んだ値のままのものだけを消す。読んだあとに区切りの中で増えた数は残る。 */
  void removeRead(List<Map.Entry<LoginNameKey, LoginFailure>> read) {
    read.forEach(entry -> failures.remove(entry.getKey(), entry.getValue()));
  }

  /** 新しい名前を数える場所を空ける。上限に届いていれば、止めていない名前のうち最後の失敗がいちばん古いものを捨てる。止めている名前は捨てない（SC17）。 */
  Room makeRoom(LoginNameKey key, OffsetDateTime now) {
    if (failures.containsKey(key) || failures.size() < capacity) {
      return Room.AVAILABLE;
    }
    Optional<Map.Entry<LoginNameKey, LoginFailure>> oldest =
        failures.entrySet().stream()
            .filter(entry -> !entry.getValue().suspends(now))
            .map(entry -> Map.entry(entry.getKey(), entry.getValue()))
            .min(Comparator.comparing(entry -> entry.getValue().lastFailedAt()));
    if (oldest.isEmpty()) {
      return Room.FULL;
    }
    failures.remove(oldest.get().getKey(), oldest.get().getValue());
    return Room.EVICTED;
  }

  /** 入れ物にある鍵の数。 */
  int lockCount() {
    return locks.size();
  }

  /** 記録に、名前から作った値も出さない。 */
  @Override
  public String toString() {
    return "LoginFailures[" + failures.size() + "]";
  }

  /** 待たずに取れたときだけ、数のないことを確かめ、持ったまま入れ物から消してから放す（SC16）。 */
  private void dropIfIdle(LoginNameKey key, ReentrantLock lock) {
    if (!lock.tryLock()) {
      return;
    }
    try {
      if (!failures.containsKey(key)) {
        locks.remove(key, lock);
      }
    } finally {
      lock.unlock();
    }
  }

  private static void acquire(ReentrantLock lock) {
    try {
      if (!lock.tryLock(LOCK_WAIT_SECONDS, TimeUnit.SECONDS)) {
        throw new LoginBusyException();
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new LoginBusyException();
    }
  }
}
