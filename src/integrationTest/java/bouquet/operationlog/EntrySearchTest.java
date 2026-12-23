package bouquet.operationlog;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.Actor;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.jdbc.core.simple.JdbcClient;

@Tag("u2")
@DisplayName("操作の記録を探す（US9.1、BR12.3、BR12.4、NFR15.3）")
class EntrySearchTest {
  private static final LocalDate DAY = LocalDate.parse("2026-04-01");

  private static JdbcClient owner;
  private static TestApp app;
  private static OperationLog log;

  @BeforeAll
  static void start() {
    var database = TestDatabase.migrated();
    owner = database.asOwner();
    app = TestApp.withoutWeb(database.app(), new TestClock("2026-04-01T00:00:00Z"));
    log = app.get(OperationLog.class);
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  @BeforeEach
  void clear() {
    owner.sql("DELETE FROM operation_entry").update();
  }

  @Test
  @DisplayName("新しい順に返し、同じ日時なら後から足したものを先にする。読んだ値はすべて返す")
  void returnsNewestFirst() {
    add("E1", "2026-04-01T01:00:00Z", "sato", "item.stopped");
    add("E2", "2026-04-01T03:00:00Z", null, "admin.created");
    add("E3", "2026-04-01T03:00:00Z", "ito", "item.stopped");
    owner.sql("UPDATE operation_entry SET anonymized_at = now() WHERE entry_id = 'E1'").update();

    var page = log.searchEntries(all(DAY, DAY), 0, 50);

    assertThat(idsIn(page.items())).containsExactly("E3", "E2", "E1");
    assertThat(page.total()).isEqualTo(3);
    assertThat(page.items().get(1))
        .isEqualTo(
            new OperationEntry(
                "E2",
                Instant.parse("2026-04-01T03:00:00Z"),
                Actor.Kind.SYSTEM,
                null,
                "admin.created",
                "item",
                "BA001",
                null,
                null,
                "内容 E2",
                null,
                false));
    assertThat(page.items().getLast().isAnonymized()).isTrue();
  }

  @Test
  @DisplayName("期間は日本時間の日で区切り、終わりの日の 23 時 59 分 59 秒を含め、次の日の 0 時を含めない")
  void dividesDaysInJapan() {
    add("BEFORE", "2026-03-31T14:59:59Z", "sato", "item.stopped");
    add("FIRST", "2026-03-31T15:00:00Z", "sato", "item.stopped");
    add("LAST", "2026-04-01T14:59:59Z", "sato", "item.stopped");
    add("AFTER", "2026-04-01T15:00:00Z", "sato", "item.stopped");

    assertThat(idsIn(log.searchEntries(all(DAY, DAY), 0, 50).items()))
        .containsExactly("LAST", "FIRST");
    assertThat(idsIn(log.searchEntries(all(DAY.minusDays(1), DAY.plusDays(1)), 0, 50).items()))
        .containsExactly("AFTER", "LAST", "FIRST", "BEFORE");
  }

  @ParameterizedTest
  @CsvSource(
      nullValues = "-",
      textBlock =
          """
          sato, -,      -,             E4 E1
          -,    -,      item.stopped,  E3 E1
          sato, -,      item.stopped,  E1
          -,    SYSTEM, -,             E2
          -,    STAFF,  -,             E4 E3 E1
          sato, SYSTEM, -,             ''
          dare, -,      -,             ''
          -,    -,      no-such-kind,  ''
          """)
  @DisplayName("担当者、操作した人の種類、操作の種類の、すべてに当てはまるものだけを返す")
  void narrowsByConditions(String staffId, Actor.Kind actorKind, String kind, String expected) {
    add("E1", "2026-04-01T01:00:00Z", "sato", "item.stopped");
    add("E2", "2026-04-01T02:00:00Z", null, "admin.created");
    add("E3", "2026-04-01T03:00:00Z", "ito", "item.stopped");
    add("E4", "2026-04-01T04:00:00Z", "sato", "item.resumed");

    var page = log.searchEntries(new EntrySearch(DAY, DAY, staffId, actorKind, kind), 0, 50);

    assertThat(String.join(" ", idsIn(page.items()))).isEqualTo(expected);
    assertThat(page.total()).isEqualTo(page.items().size());
  }

  @Test
  @DisplayName("50 件ずつ返し、ない場所を頼まれたら最後のページを返す")
  void dividesPages() {
    for (var i = 1; i <= 101; i++) {
      add("E%03d".formatted(i), "2026-04-01T01:00:00Z", "sato", "item.stopped");
    }

    var second = log.searchEntries(all(DAY, DAY), 50, 50);
    assertThat(second.items()).hasSize(50);
    assertThat(second.items().getFirst().entryId()).isEqualTo("E051");
    var last = log.searchEntries(all(DAY, DAY), 5_000, 50);
    assertThat(idsIn(last.items())).containsExactly("E001");
    assertThat(List.of(last.total(), last.offset(), last.number())).containsExactly(101, 100, 3);
  }

  private static EntrySearch all(LocalDate from, LocalDate to) {
    return new EntrySearch(from, to, null, null, null);
  }

  private static List<String> idsIn(List<OperationEntry> entries) {
    return entries.stream().map(OperationEntry::entryId).toList();
  }

  private static void add(String entryId, String occurredAt, String staffId, String kind) {
    owner
        .sql(
            """
            INSERT INTO operation_entry (entry_id, occurred_at, actor_kind, staff_id,
                operation_kind, target_kind, target_id, content)
              VALUES (:id, :at::timestamptz, :actorKind, :staffId, :kind, 'item', 'BA001', :content)
            """)
        .param("id", entryId)
        .param("at", occurredAt)
        .param("actorKind", staffId == null ? "system" : "staff")
        .param("staffId", staffId)
        .param("kind", kind)
        .param("content", "内容 " + entryId)
        .update();
  }
}
