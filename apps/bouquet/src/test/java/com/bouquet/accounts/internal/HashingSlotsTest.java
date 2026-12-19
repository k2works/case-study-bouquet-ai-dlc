package com.bouquet.accounts.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** パスワードの計算の番の、数と待つ時間の上限を確かめます（NFR1.11）。 */
@Tag("u2")
class HashingSlotsTest {

  @Test
  void 番は_8_つで_待つのは_2_秒までである() {
    assertThat(HashingSlots.LIMIT).isEqualTo(8);
    assertThat(HashingSlots.WAIT).isEqualTo(Duration.ofSeconds(2));
  }

  @Test
  void 番に入ったら_処理の結果を返し_番を返す() {
    HashingSlots slots = new HashingSlots(1, Duration.ZERO);

    assertThat(slots.inSlot(() -> "1 回目")).isEqualTo("1 回目");
    assertThat(slots.inSlot(() -> "2 回目")).isEqualTo("2 回目");
  }

  @Test
  void 処理が失敗しても_番を返す() {
    HashingSlots slots = new HashingSlots(1, Duration.ZERO);

    assertThatThrownBy(() ->
            slots.inSlot(() -> {
              throw new IllegalArgumentException("処理の失敗");
            }))
        .isInstanceOf(IllegalArgumentException.class);

    assertThat(slots.inSlot(() -> "次")).isEqualTo("次");
  }

  @Test
  void 番がいっぱいなら_処理を動かさずに故障にし_空けば待っていた人が入る() {
    HashingSlots slots = new HashingSlots(1, Duration.ZERO);
    HashingSlots patient = new HashingSlots(1, Duration.ofSeconds(30));

    assertThatThrownBy(() -> slots.inSlot(() -> slots.inSlot(() -> "入れない")))
        .isInstanceOf(IllegalStateException.class);

    CountDownLatch entered = new CountDownLatch(1);
    CountDownLatch finish = new CountDownLatch(1);
    CompletableFuture<String> first =
        CompletableFuture.supplyAsync(() ->
            patient.inSlot(() -> {
              entered.countDown();
              return await(finish);
            }));
    await(entered);
    CompletableFuture<String> waiting =
        CompletableFuture.supplyAsync(() -> patient.inSlot(() -> "待って入った"));
    finish.countDown();

    assertThat(waiting.join()).isEqualTo("待って入った");
    assertThat(first.join()).isEqualTo("終わり");
  }

  private static String await(CountDownLatch latch) {
    try {
      latch.await();
      return "終わり";
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }
}
