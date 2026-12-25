package com.example.bouquet;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 測った時間を集め、結果のファイルに残す。操作の名前と時間だけを書き、入力した値は書かない。
 *
 * <p>何人かの操作を同時に測れるように、記録は 1 つずつ順に足す。
 */
public final class PerfReport {

  /** 見えるまでの時間の上限（NFR1.1）。 */
  private static final Duration LIMIT = Duration.ofSeconds(2);

  private final Map<String, Duration> firstTimes = new LinkedHashMap<>();
  private final Map<String, List<Duration>> times = new LinkedHashMap<>();
  private final List<String> notes = new ArrayList<>();

  /** 操作の時間を測って足し、操作の答えを返す。 */
  public <T> T measure(String operation, Supplier<T> action) {
    long start = System.nanoTime();
    T answer = action.get();
    add(operation, Duration.ofNanos(System.nanoTime() - start));
    return answer;
  }

  /** 操作の時間を測って足す。起動した直後の 1 回目は、数えずに参考として残す（PD5）。 */
  public void measureAfterFirst(String operation, Runnable action) {
    long start = System.nanoTime();
    action.run();
    Duration time = Duration.ofNanos(System.nanoTime() - start);
    if (firstTimes.putIfAbsent(operation, time) != null) {
      add(operation, time);
    }
  }

  /** ほかの方法で測った時間（ブラウザーの要求の時刻など）を足す。操作ごとに 1 回目は数えず、参考として残す（PD5）。 */
  public void recordAfterFirst(String operation, Duration time) {
    if (firstTimes.putIfAbsent(operation, time) != null) {
      add(operation, time);
    }
  }

  /** 結果に添える文を足す。 */
  public void note(String text) {
    notes.add(text);
  }

  /** 操作ごとの、測った時間。 */
  public synchronized Map<String, List<Duration>> times() {
    return Collections.unmodifiableMap(times);
  }

  /** 真ん中の値。 */
  public Duration median(String operation) {
    List<Duration> sorted = times.get(operation).stream().sorted().toList();
    int half = sorted.size() / 2;
    return sorted.size() % 2 == 1
        ? sorted.get(half)
        : sorted.get(half - 1).plus(sorted.get(half)).dividedBy(2);
  }

  /** 短い順に並べて 95% にあたる値。20 回なら 19 番目。 */
  public Duration percentile95(String operation) {
    List<Duration> sorted = times.get(operation).stream().sorted().toList();
    return sorted.get((int) Math.ceil(sorted.size() * 0.95) - 1);
  }

  /** 2 秒以内だった割合が、決めた値に届かない操作。 */
  public List<String> slowerThan(double requiredRatio) {
    return times.entrySet().stream()
        .filter(entry -> withinLimit(entry.getValue()) < requiredRatio * entry.getValue().size())
        .map(Map.Entry::getKey)
        .toList();
  }

  /** 測った日と PC のことを添えて、結果を target/perf に書く。 */
  public void write(String fileName, String title) {
    List<String> lines = new ArrayList<>();
    lines.add("# " + title);
    lines.add("");
    lines.add(
        "- 測った日時：" + LocalDateTime.now(ZoneId.of("Asia/Tokyo")).truncatedTo(ChronoUnit.SECONDS));
    lines.add("- CPU：" + System.getenv("PROCESSOR_IDENTIFIER") + "、" + processors() + " スレッド");
    lines.add("- メモリー：%.1f GB".formatted(memoryGigabytes()));
    lines.add("- Java：" + Runtime.version());
    notes.forEach(note -> lines.add("- " + note));
    lines.add("");
    lines.add("| 操作 | 数えた回数 | 2 秒以内 | 真ん中 (ms) | 95% (ms) | 最大 (ms) | 参考：1 回目 (ms) |");
    lines.add("| :--- | ---: | ---: | ---: | ---: | ---: | ---: |");
    times.forEach((operation, measured) ->
        lines.add(
            "| %s | %d | %d | %d | %d | %d | %s |"
                .formatted(
                    operation,
                    measured.size(),
                    withinLimit(measured),
                    median(operation).toMillis(),
                    percentile95(operation).toMillis(),
                    Collections.max(measured).toMillis(),
                    firstTimes.containsKey(operation)
                        ? firstTimes.get(operation).toMillis()
                        : "-")));
    try {
      Path folder = Files.createDirectories(Path.of("target", "perf"));
      Files.write(folder.resolve(fileName), lines);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    lines.forEach(System.out::println);
  }

  private synchronized void add(String operation, Duration time) {
    times.computeIfAbsent(operation, _ -> new ArrayList<>()).add(time);
  }

  private static long withinLimit(List<Duration> measured) {
    return measured.stream().filter(time -> time.compareTo(LIMIT) <= 0).count();
  }

  private static int processors() {
    return Runtime.getRuntime().availableProcessors();
  }

  private static double memoryGigabytes() {
    var system =
        ManagementFactory.getPlatformMXBean(com.sun.management.OperatingSystemMXBean.class);
    return system.getTotalMemorySize() / (1024.0 * 1024 * 1024);
  }
}
