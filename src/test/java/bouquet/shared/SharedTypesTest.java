package bouquet.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u1")
@DisplayName("共通の形（K1、NFR4.2、NFR15.2）")
class SharedTypesTest {

  @Test
  @DisplayName("秘密の値は、文字にすると伏せ字になる")
  void hidesSecret() {
    var secret = new Secret("himitsu-no-atai");

    assertThat(secret.toString()).doesNotContain("himitsu");
    assertThat("値: " + List.of(secret)).doesNotContain("himitsu");
    assertThat(secret.reveal()).isEqualTo("himitsu-no-atai");
  }

  @Test
  @DisplayName("番号は、後から作ったものほど後に並び、重ならない")
  void ordersIdsByTime() {
    var ids =
        new TimeOrderedIds(Clock.fixed(Instant.parse("2026-04-01T00:00:00Z"), ZoneOffset.UTC));

    var sameMoment = IntStream.range(0, 10_000).mapToObj(i -> ids.next()).toList();

    assertThat(sameMoment).isSorted().doesNotHaveDuplicates().allMatch(id -> id.length() == 36);
    assertThat(
            new TimeOrderedIds(Clock.fixed(Instant.parse("2026-04-02T00:00:00Z"), ZoneOffset.UTC))
                .next())
        .isGreaterThan(sameMoment.getLast());
  }

  @Test
  @DisplayName("日付、金額、日時を、日本語の形で示す")
  void formatsJapanese() {
    assertThat(JapaneseText.date(LocalDate.of(2026, 4, 3))).isEqualTo("4月3日（金）");
    assertThat(JapaneseText.shortDate(LocalDate.of(2026, 4, 3))).isEqualTo("4/3");
    assertThat(JapaneseText.money(2500)).isEqualTo("2,500円");
    assertThat(JapaneseText.money(0)).isEqualTo("0円");
    assertThat(JapaneseText.dateTime(Instant.parse("2026-04-01T00:15:00Z"))).isEqualTo("4月1日 9:15");
  }

  @Test
  @DisplayName("変えた時刻は、今日なら時刻だけ、前の日なら日付も示す")
  void formatsChangedTime() {
    var changedAt = Instant.parse("2026-04-06T00:20:00Z");

    assertThat(JapaneseText.timeSeenAt(changedAt, Instant.parse("2026-04-06T05:00:00Z")))
        .isEqualTo("9:20");
    assertThat(JapaneseText.timeSeenAt(changedAt, Instant.parse("2026-04-06T15:00:00Z")))
        .isEqualTo("4月6日 9:20");
  }
}
