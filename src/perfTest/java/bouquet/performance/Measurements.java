package bouquet.performance;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.function.Supplier;

/** 操作ごとの時間を集め、50%、95%、最大の値を出す。複数の処理から同時に使える。 */
final class Measurements {
  private final Map<String, List<Long>> nanosByOperation = new ConcurrentSkipListMap<>();

  private final List<String> notes = Collections.synchronizedList(new ArrayList<>());

  /** 結果のファイルに残す、測り方の事実（負荷の平均、失敗した種類の数など）。 */
  void note(String line) {
    notes.add(line);
  }

  <T> T measure(String operation, Supplier<T> work) {
    var start = System.nanoTime();
    var result = work.get();
    var taken = System.nanoTime() - start;
    nanosByOperation
        .computeIfAbsent(operation, any -> Collections.synchronizedList(new ArrayList<>()))
        .add(taken);
    return result;
  }

  /** 決まった回数以上を測り、95% の値が上限の内に収まっていること。 */
  void assertWithin(String prefix, int minimumCount, Duration limit) {
    var chosen =
        nanosByOperation.keySet().stream().filter(name -> name.startsWith(prefix)).toList();
    assertThat(chosen).as("測った操作: " + prefix).isNotEmpty();
    assertThat(chosen)
        .allSatisfy(name -> {
          assertThat(nanosByOperation.get(name)).hasSizeGreaterThanOrEqualTo(minimumCount);
          assertThat(percentile(name, 95)).as(name + " の 95%").isLessThanOrEqualTo(limit);
        });
  }

  private Duration percentile(String operation, int percent) {
    var sorted = nanosByOperation.get(operation).stream().sorted().toList();
    var position = (int) Math.ceil(sorted.size() * percent / 100.0) - 1;
    return Duration.ofNanos(sorted.get(position));
  }

  /** 日時、PC、入れた件数、操作ごとの時間を 1 つのファイルに書く。 */
  void write(Path file, String title, Map<String, Integer> counts) throws IOException {
    var text = new StringBuilder("# " + title + "\n\n");
    text.append("- 日時: ")
        .append(LocalDateTime.now(ZoneId.of("Asia/Tokyo")).truncatedTo(ChronoUnit.SECONDS))
        .append('\n');
    text.append(
        "- PC: %s %s、%s、処理装置 %d個、Java %s%n"
            .formatted(
                System.getProperty("os.name"),
                System.getProperty("os.version"),
                System.getProperty("os.arch"),
                Runtime.getRuntime().availableProcessors(),
                System.getProperty("java.version")));
    text.append("- 入れた件数: ").append(counts).append('\n');
    synchronized (notes) {
      notes.forEach(note -> text.append("- ").append(note).append('\n'));
    }
    text.append('\n');
    text.append("| 操作 | 回数 | 50% (ms) | 95% (ms) | 最大 (ms) |\n|---|---|---|---|---|\n");
    nanosByOperation.forEach((name, all) ->
        text.append(
            "| %s | %d | %d | %d | %d |%n"
                .formatted(
                    name,
                    all.size(),
                    percentile(name, 50).toMillis(),
                    percentile(name, 95).toMillis(),
                    percentile(name, 100).toMillis())));
    Files.createDirectories(file.getParent());
    Files.writeString(file, text);
    System.out.println(text);
  }
}
