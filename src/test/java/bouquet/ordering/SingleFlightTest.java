package bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u7")
@DisplayName("読み取りの共有（2 つの登録が 2 秒の結果を共有する。失敗は取り置かない）")
class SingleFlightTest {
  @Test
  @DisplayName("取り置く間は、2 回目の呼び出しが読み取りをやり直さない")
  void sharesWithinTheKeptTime() {
    var now = new AtomicLong();
    var flight = new SingleFlight<Integer>(Duration.ofSeconds(2), now::get);
    var loads = new AtomicInteger();

    var first = flight.get(loads::incrementAndGet);
    now.set(Duration.ofMillis(1999).toNanos());
    var second = flight.get(loads::incrementAndGet);

    assertThat(first).isEqualTo(1);
    assertThat(second).isEqualTo(1);
    assertThat(loads).hasValue(1);
  }

  @Test
  @DisplayName("取り置く時間を過ぎたら、読み直す")
  void reloadsAfterTheKeptTime() {
    var now = new AtomicLong();
    var flight = new SingleFlight<Integer>(Duration.ofSeconds(2), now::get);
    var loads = new AtomicInteger();

    flight.get(loads::incrementAndGet);
    now.set(Duration.ofSeconds(2).toNanos());

    assertThat(flight.get(loads::incrementAndGet)).isEqualTo(2);
  }

  @Test
  @DisplayName("失敗は取り置かず、次の呼び出しが読み直す")
  void doesNotKeepFailures() {
    var flight = new SingleFlight<Integer>(Duration.ofSeconds(2), () -> 0L);

    assertThatThrownBy(() ->
            flight.get(() -> {
              throw new IllegalStateException("失敗");
            }))
        .isInstanceOf(IllegalStateException.class);

    assertThat(flight.get(() -> 7)).isEqualTo(7);
  }

  @Test
  @DisplayName("同時の呼び出しは 1 回の読み取りにまとまる")
  void concurrentCallsLoadOnce() throws Exception {
    var flight = new SingleFlight<Integer>(Duration.ofSeconds(5));
    var loads = new AtomicInteger();
    var threads =
        java.util.stream.IntStream.range(0, 4)
            .mapToObj(i ->
                Thread.ofPlatform()
                    .start(() ->
                        flight.get(() -> {
                          try {
                            Thread.sleep(200);
                          } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                          }
                          return loads.incrementAndGet();
                        })))
            .toList();
    for (var thread : threads) {
      thread.join();
    }

    assertThat(loads).hasValue(1);
  }

  @Test
  @DisplayName("待っている途中で止められたら、割り込みを残して内部の失敗にする")
  void interruptedWhileWaiting() throws Exception {
    var flight = new SingleFlight<Integer>(Duration.ofSeconds(5));
    var inside = new java.util.concurrent.CountDownLatch(1);
    var release = new java.util.concurrent.CountDownLatch(1);
    var holder =
        Thread.ofPlatform()
            .start(() ->
                flight.get(() -> {
                  inside.countDown();
                  try {
                    release.await();
                  } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                  }
                  return 1;
                }));
    inside.await();
    var failure = new java.util.concurrent.atomic.AtomicReference<Throwable>();
    var waiter =
        Thread.ofPlatform()
            .start(() -> {
              try {
                flight.get(() -> 2);
              } catch (RuntimeException e) {
                failure.set(e);
              }
            });
    Thread.sleep(200);
    waiter.interrupt();
    waiter.join();
    release.countDown();
    holder.join();

    assertThat(failure.get()).isInstanceOf(IllegalStateException.class);
  }
}
