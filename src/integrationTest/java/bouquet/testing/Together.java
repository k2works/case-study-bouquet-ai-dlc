package bouquet.testing;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;

/** 始まりをそろえて、いくつもの処理を同時に動かす。 */
public final class Together {
  private Together() {}

  /** count 個の処理を同時に始め、番号の順に結果を返す。失敗した処理は、例外を結果として返す。 */
  public static List<Object> run(int count, IntFunction<Object> work) {
    return run(count, work, Duration.ofSeconds(60));
  }

  /** 終わるまで、長くて limit を待つ。 */
  public static List<Object> run(int count, IntFunction<Object> work, Duration limit) {
    var barrier = new CyclicBarrier(count);
    try (var executor = Executors.newFixedThreadPool(count)) {
      var futures = new ArrayList<Future<Object>>();
      for (var i = 0; i < count; i++) {
        var number = i;
        Callable<Object> task =
            () -> {
              barrier.await(10, TimeUnit.SECONDS);
              return work.apply(number);
            };
        futures.add(executor.submit(task));
      }
      return futures.stream().map(future -> resultOf(future, limit)).toList();
    }
  }

  private static Object resultOf(Future<Object> future, Duration limit) {
    try {
      return future.get(limit.toSeconds(), TimeUnit.SECONDS);
    } catch (ExecutionException e) {
      return e.getCause();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return e;
    } catch (java.util.concurrent.TimeoutException e) {
      return e;
    }
  }
}
