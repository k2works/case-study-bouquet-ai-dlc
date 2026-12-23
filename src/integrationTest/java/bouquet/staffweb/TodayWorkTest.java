package bouquet.staffweb;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.staffweb.StaffWebRegistry.Link;
import bouquet.staffweb.TodayWork.NoticeBatch;
import bouquet.staffweb.TodayWork.Severity;
import bouquet.staffweb.TodayWork.TodoNotice;
import java.time.Duration;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u3")
@DisplayName("今日の作業の部品（US3.4、BR18.3、BR18.4、NFR1.11、NFR2.9、NFR8.5、K10）")
class TodayWorkTest {
  private static TodoNotice notice(String kind, int order, String title) {
    return new TodoNotice(kind, order, Severity.ATTENTION, title, null, new Link("見る", "/x"), null);
  }

  private static NoticeBatch batch(String kind, int order, int count) {
    var notices = new ArrayList<TodoNotice>();
    IntStream.range(0, count).forEach(i -> notices.add(notice(kind, order, kind + " " + i)));
    return new NoticeBatch(count, notices);
  }

  @Test
  @DisplayName("種類は、order の小さい順に並び、後から足せる")
  void ordersKinds() {
    var work = new TodayWork();
    work.registerNoticeSource("期限", 40, () -> batch("期限", 40, 1));
    work.registerNoticeSource("間に合わない不足", 10, () -> batch("間に合わない不足", 10, 1));
    work.registerNoticeSource("未入荷", 30, () -> batch("未入荷", 30, 1));

    assertThat(work.readAll().sections())
        .extracting(TodayWork.Section::kind)
        .containsExactly("間に合わない不足", "未入荷", "期限");
    work.close();
  }

  @Test
  @DisplayName("種類ごとに 10 件までを示し、全部の数は total で伝える（BR18.1）")
  void limitsToTen() {
    var work = new TodayWork();
    work.registerNoticeSource("不足", 10, () -> batch("不足", 10, 12));

    var section = work.readAll().sections().getFirst();

    assertThat(section.notices()).hasSize(10);
    assertThat(section.total()).isEqualTo(12);
    assertThat(section.failed()).isFalse();
    work.close();
  }

  @Test
  @DisplayName("1 つの種類が失敗しても、ほかの種類は出し、失敗した種類だけが「読み込めませんでした」になる。出来事を残す（BR18.4）")
  void isolatesFailure() {
    var work = new TodayWork();
    work.registerNoticeSource("不足", 10, () -> batch("不足", 10, 2));
    work.registerNoticeSource(
        "期限",
        40,
        () -> {
          throw new IllegalStateException("壊れた");
        });

    var sections = work.readAll().sections();

    assertThat(sections.get(0).failed()).isFalse();
    assertThat(sections.get(0).notices()).hasSize(2);
    assertThat(sections.get(1).failed()).isTrue();
    assertThat(sections.get(1).notices()).isEmpty();
    work.close();
  }

  @Test
  @DisplayName("1.5 秒で打ち切り、遅い種類だけを失敗にして、ほかの種類は待たずに出す（NFR1.11）")
  void cutsOffSlowSource() {
    var work = new TodayWork();
    work.registerNoticeSource("不足", 10, () -> batch("不足", 10, 1));
    work.registerNoticeSource(
        "遅い",
        20,
        () -> {
          sleep(Duration.ofSeconds(10));
          return batch("遅い", 20, 1);
        });
    var started = System.nanoTime();

    var sections = work.readAll().sections();

    var elapsed = Duration.ofNanos(System.nanoTime() - started);
    assertThat(elapsed)
        .isLessThan(Duration.ofMillis(2_500))
        .isGreaterThanOrEqualTo(Duration.ofMillis(1_400));
    assertThat(sections.get(0).failed()).isFalse();
    assertThat(sections.get(1).failed()).isTrue();
    work.close();
  }

  @Test
  @DisplayName("遅い種類が 3 つあっても、打ち切りは足し算にならず、全体は約 1.5 秒で終わる（NFR1.11）")
  void cutsOffSeveralSlowSourcesTogether() {
    var work = new TodayWork();
    work.registerNoticeSource("不足", 10, () -> batch("不足", 10, 1));
    for (var i = 0; i < 3; i++) {
      var order = 20 + i;
      work.registerNoticeSource(
          "遅い" + i,
          order,
          () -> {
            sleep(Duration.ofSeconds(10));
            return batch("遅い", order, 1);
          });
    }
    var started = System.nanoTime();

    var sections = work.readAll().sections();

    assertThat(Duration.ofNanos(System.nanoTime() - started))
        .isLessThan(Duration.ofMillis(2_200))
        .isGreaterThanOrEqualTo(Duration.ofMillis(1_400));
    assertThat(sections.stream().filter(TodayWork.Section::failed)).hasSize(3);
    assertThat(sections.getFirst().failed()).isFalse();
    work.close();
  }

  @Test
  @DisplayName("ほかの人の読み込みで枠がふさがっていても、待った時間は打ち切りに数えない（NFR1.11）")
  void doesNotCountQueueTime() throws Exception {
    var work = new TodayWork();
    work.registerNoticeSource(
        "遅い",
        10,
        () -> {
          sleep(Duration.ofSeconds(1));
          return batch("遅い", 10, 1);
        });
    // 3 人が同時に開くと、6 件の読み込みが 4 本の枠に並ぶ。3 つ目の「遅い」は、1 秒待ってから 1 秒かかる。
    work.registerNoticeSource("速い", 20, () -> batch("速い", 20, 1));
    try (var pool = java.util.concurrent.Executors.newFixedThreadPool(8)) {
      var first = new ArrayList<java.util.concurrent.Future<TodayWork.Today>>();
      for (var i = 0; i < 3; i++) {
        first.add(pool.submit(work::readAll));
      }
      for (var future : first) {
        var today = future.get();
        assertThat(today.sections()).allMatch(section -> !section.failed());
      }
    }
    work.close();
  }

  @Test
  @DisplayName("種類ごとに別々に、4 つまで同時に読む。6 種類が 0.4 秒ずつなら、2 回に分けて 1 秒かからない（NFR8.5）")
  void readsInParallelUpToFour() {
    var work = new TodayWork();
    var running = new AtomicInteger();
    var peak = new AtomicInteger();
    for (var i = 0; i < 6; i++) {
      var kind = "種類" + i;
      var order = i;
      work.registerNoticeSource(
          kind,
          order,
          () -> {
            peak.accumulateAndGet(running.incrementAndGet(), Math::max);
            sleep(Duration.ofMillis(400));
            running.decrementAndGet();
            return batch(kind, order, 1);
          });
    }
    var started = System.nanoTime();

    var sections = work.readAll().sections();

    var elapsed = Duration.ofNanos(System.nanoTime() - started);
    assertThat(sections).noneMatch(TodayWork.Section::failed);
    assertThat(peak.get()).isEqualTo(4);
    assertThat(elapsed)
        .isLessThan(Duration.ofMillis(1_400))
        .isGreaterThanOrEqualTo(Duration.ofMillis(780));
    work.close();
  }

  @Test
  @DisplayName("失敗した 1 種類だけを読み直せる")
  void rereadsOneKind() {
    var work = new TodayWork();
    var attempts = new AtomicInteger();
    work.registerNoticeSource(
        "不足",
        10,
        () -> {
          if (attempts.incrementAndGet() == 1) {
            throw new IllegalStateException("一度だけ失敗");
          }
          return batch("不足", 10, 1);
        });

    assertThat(work.readAll().sections().getFirst().failed()).isTrue();
    var again = work.read("不足");

    assertThat(again.failed()).isFalse();
    assertThat(again.notices()).hasSize(1);
    assertThat(work.read("ない種類")).isNull();
    work.close();
  }

  @Test
  @DisplayName("数の知らせも、種類と同じように、失敗がほかを止めない")
  void readsCounts() {
    var work = new TodayWork();
    work.registerTodayCount("期限が来た入荷分", 20, () -> 3, new Link("見る", "/disposals"));
    work.registerTodayCount(
        "壊れた数",
        10,
        () -> {
          throw new IllegalStateException("壊れた");
        },
        new Link("見る", "/x"));

    var counts = work.readAll().counts();

    assertThat(counts).extracting(TodayWork.CountResult::label).containsExactly("壊れた数", "期限が来た入荷分");
    assertThat(counts.get(0).value()).isNull();
    assertThat(counts.get(1).value()).isEqualTo(3);
    work.close();
  }

  private static void sleep(Duration duration) {
    try {
      Thread.sleep(duration);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}
