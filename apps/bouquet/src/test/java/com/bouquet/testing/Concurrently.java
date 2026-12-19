package com.bouquet.testing;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

/** 同じ処理を、いっせいに動かします。 */
public final class Concurrently {

  private Concurrently() {}

  /** 指定した数だけ同時に動かし、すべての結果を返します。 */
  public static <T> List<T> run(int count, Callable<T> task) throws InterruptedException {
    CyclicBarrier startLine = new CyclicBarrier(count);
    try (var executor = Executors.newFixedThreadPool(count)) {
      List<Callable<T>> tasks =
          IntStream.range(0, count)
              .<Callable<T>>mapToObj(i ->
                  () -> {
                    startLine.await();
                    return task.call();
                  })
              .toList();
      return executor.invokeAll(tasks).stream().map(Concurrently::resultOf).toList();
    }
  }

  private static <T> T resultOf(Future<T> future) {
    try {
      return future.get();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    } catch (ExecutionException e) {
      throw new IllegalStateException(e.getCause());
    }
  }
}
