package com.example.bouquet.productcatalog.application;

import java.time.Duration;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

/** 写真を読み解く席。同時に読み解くのは 2 件までにし、来た順に渡す（SC7、LC14）。 */
@Component
public class PhotoSeats {

  /** 席の数。 */
  static final int SEATS = 2;

  private final Semaphore seats = new Semaphore(SEATS, true);

  /** 決めた時間まで席を待つ。取れれば真。取れたら、必ず {@link #give()} で返す。 */
  public boolean tryTake(Duration wait) {
    try {
      return seats.tryAcquire(wait.toNanos(), TimeUnit.NANOSECONDS);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      return false;
    }
  }

  /** 席を返す。 */
  public void give() {
    seats.release();
  }
}
