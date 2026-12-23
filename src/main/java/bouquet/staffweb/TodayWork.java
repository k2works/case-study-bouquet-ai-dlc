package bouquet.staffweb;

import bouquet.staffweb.StaffWebRegistry.Link;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.stereotype.Component;

/**
 * 今日の作業（S2）の知らせの集まり（K10）。U3 が作り、U4、U5、U7 が知らせの種類を足す。
 *
 * <p>種類ごとに別々に読み、専用の 4 本の枠で同時に動かす。1 つの種類が 1.5 秒で終わらなくても、失敗しても、ほかの種類は出す。 失敗は「読み込めませんでした」と示すため、画面の側で
 * {@link Section#failed()} を見る。
 */
@Component
public class TodayWork implements DisposableBean {
  /** 1 つの種類を待つ上限（NFR1.11）。 */
  public static final Duration LIMIT = Duration.ofMillis(1_500);

  private static final Duration QUEUE_LIMIT = Duration.ofSeconds(30);

  /** 種類ごとに示す件数の上限（BR18.1）。 */
  public static final int NOTICES_PER_KIND = 10;

  /** 同時に読む種類の数。主なつなぎ 20 本のうち、4 本まで（NFR8.5）。 */
  static final int PARALLEL_READS = 4;

  private static final Logger LOG = LoggerFactory.getLogger(TodayWork.class);

  /** 知らせの重さ。画面では、文字と記号でも見分けられるようにする。 */
  public enum Severity {
    CRITICAL,
    ATTENTION,
    INFO
  }

  /**
   * 知らせ 1 件。
   *
   * @param context ほかの単位が足すリンク（K11）の行き先を作る値。不足の行なら、単品、日、本数
   */
  public record TodoNotice(
      String kind,
      int order,
      Severity severity,
      String title,
      @Nullable String detail,
      @Nullable Link link,
      @Nullable LocalDate sortDate,
      Map<String, String> context) {

    public TodoNotice(
        String kind,
        int order,
        Severity severity,
        String title,
        @Nullable String detail,
        @Nullable Link link,
        @Nullable LocalDate sortDate) {
      this(kind, order, severity, title, detail, link, sortDate, Map.of());
    }
  }

  /**
   * 1 つの種類が返すもの。
   *
   * @param total 全部の数。notices は、多くても 10 件に切る
   */
  public record NoticeBatch(int total, List<TodoNotice> notices) {}

  /** 画面に示す、1 つの種類。 */
  public record Section(
      String kind, int order, int total, List<TodoNotice> notices, boolean failed) {}

  /** 画面に示す、数の知らせ 1 つ。読めなかったときの value は null。 */
  public record CountResult(String label, int order, @Nullable Integer value, Link link) {}

  /** 今日の作業の全体。 */
  public record Today(List<Section> sections, List<CountResult> counts) {}

  private record NoticeSource(String kind, int order, Supplier<NoticeBatch> load) {}

  private record CountSource(String label, int order, IntSupplier load, Link link) {}

  private final List<NoticeSource> sources = new CopyOnWriteArrayList<>();
  private final List<CountSource> countSources = new CopyOnWriteArrayList<>();
  private final ExecutorService executor = Executors.newFixedThreadPool(PARALLEL_READS, threads());

  /** 知らせの種類を足す。load は、読むたびに呼ぶ。 */
  public void registerNoticeSource(String kind, int order, Supplier<NoticeBatch> load) {
    sources.add(new NoticeSource(kind, order, load));
  }

  /** 数の知らせを足す。 */
  public void registerTodayCount(String label, int order, IntSupplier load, Link link) {
    countSources.add(new CountSource(label, order, load, link));
  }

  /** すべての種類を、別々に、同時に読む。 */
  public Today readAll() {
    var ordered = sources.stream().sorted(Comparator.comparingInt(NoticeSource::order)).toList();
    var orderedCounts =
        countSources.stream().sorted(Comparator.comparingInt(CountSource::order)).toList();
    var sectionFutures = ordered.stream().map(source -> start(source.load()::get)).toList();
    var countFutures =
        orderedCounts.stream().map(source -> start(source.load()::getAsInt)).toList();
    var sections = new ArrayList<Section>();
    for (var i = 0; i < ordered.size(); i++) {
      sections.add(sectionOf(ordered.get(i), sectionFutures.get(i)));
    }
    var counts = new ArrayList<CountResult>();
    for (var i = 0; i < orderedCounts.size(); i++) {
      counts.add(countOf(orderedCounts.get(i), countFutures.get(i)));
    }
    return new Today(List.copyOf(sections), List.copyOf(counts));
  }

  /** 1 つの種類だけを読み直す。ない種類なら null。 */
  public @Nullable Section read(String kind) {
    return sources.stream()
        .filter(source -> source.kind().equals(kind))
        .findFirst()
        .map(source -> sectionOf(source, start(source.load()::get)))
        .orElse(null);
  }

  private <T> Started<T> start(Callable<T> work) {
    var begun = new CompletableFuture<Long>();
    var future =
        executor.submit(() -> {
          begun.complete(System.nanoTime());
          return work.call();
        });
    return new Started<>(future, begun);
  }

  /**
   * 読み込みと、枠に入って動き始めた時刻。1.5 秒は、動き始めた時刻から数える。
   *
   * <p>ほかの人の読み込みで枠がふさがっている間（待ち行列）は、数えない。遅い種類が複数あっても、それぞれの期限は同じ時刻から始まるため、全体は約 1.5 秒で終わる。
   */
  private record Started<T>(Future<T> future, CompletableFuture<Long> begun) {}

  private Section sectionOf(NoticeSource source, Started<NoticeBatch> future) {
    var batch = await(source.kind(), future);
    if (batch == null) {
      return new Section(source.kind(), source.order(), 0, List.of(), true);
    }
    var notices = batch.notices().stream().limit(NOTICES_PER_KIND).toList();
    return new Section(
        source.kind(), source.order(), Math.max(batch.total(), notices.size()), notices, false);
  }

  private CountResult countOf(CountSource source, Started<Integer> future) {
    return new CountResult(
        source.label(), source.order(), await(source.label(), future), source.link());
  }

  /** 動き始めてから 1.5 秒を待ち、終わらない、または失敗したときは null を返して、出来事を残す。 */
  private <T> @Nullable T await(String kind, Started<T> started) {
    var future = started.future();
    try {
      // 枠が空くのを待つ時間には、安全のための大きな上限だけを置く。
      var begunAt = started.begun().get(QUEUE_LIMIT.toSeconds(), TimeUnit.SECONDS);
      var left = LIMIT.toNanos() - (System.nanoTime() - begunAt);
      return future.get(Math.max(left, 0), TimeUnit.NANOSECONDS);
    } catch (TimeoutException e) {
      future.cancel(true);
      logFailure(kind, "timeout");
    } catch (ExecutionException e) {
      logFailure(kind, e.getCause().getClass().getSimpleName());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      future.cancel(true);
      logFailure(kind, "interrupted");
    }
    return null;
  }

  /** 失敗の中身は、知らせの種類と原因の種類だけを残す。個人の情報は含めない（NFR4.8）。 */
  private static void logFailure(String kind, String cause) {
    LOG.atWarn()
        .addKeyValue("event", "todo.source-failed")
        .addKeyValue("kind", kind)
        .addKeyValue("cause", cause)
        .log("今日の作業の知らせを読み込めませんでした。");
  }

  @Override
  public void destroy() {
    close();
  }

  void close() {
    executor.shutdownNow();
  }

  private static ThreadFactory threads() {
    var number = new AtomicInteger();
    return task -> {
      var thread = new Thread(task, "today-work-" + number.incrementAndGet());
      thread.setDaemon(true);
      return thread;
    };
  }
}
