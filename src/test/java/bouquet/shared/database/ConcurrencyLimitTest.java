package bouquet.shared.database;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u1")
@DisplayName("同時の数の上限（NFR7.2）")
class ConcurrencyLimitTest {

  @Test
  @DisplayName("上限まで使われていて空きが出なければ、何もせずに断る")
  void rejectsWhenFull() throws Exception {
    var limit = new ConcurrencyLimit(2, Duration.ofMillis(50));
    var started = new CountDownLatch(2);
    var release = new CountDownLatch(1);
    try (var executor = Executors.newFixedThreadPool(2)) {
      for (var i = 0; i < 2; i++) {
        executor.execute(() ->
            limit.run(() -> {
              started.countDown();
              return await(release);
            }));
      }
      assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();

      assertThatThrownBy(() -> limit.run(() -> "動いた")).isInstanceOf(BusyException.class);

      release.countDown();
    }
    assertThat(limit.run(() -> "動いた")).isEqualTo("動いた");
  }

  @Test
  @DisplayName("処理が失敗しても、空きを戻す")
  void releasesAfterFailure() {
    var limit = new ConcurrencyLimit(1, Duration.ofMillis(50));

    assertThatThrownBy(() ->
            limit.run(() -> {
              throw new IllegalStateException("失敗");
            }))
        .isInstanceOf(IllegalStateException.class);

    assertThat(limit.run(() -> "動いた")).isEqualTo("動いた");
  }

  private static boolean await(CountDownLatch latch) {
    try {
      return latch.await(5, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return false;
    }
  }
}
