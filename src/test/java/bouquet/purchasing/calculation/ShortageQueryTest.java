package bouquet.purchasing.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u4")
@DisplayName("入荷の前後の不足の比べ（BR24.5、NFR1.23）")
class ShortageQueryTest {
  private static final LocalDate D10 = LocalDate.of(2026, 4, 10);
  private static final LocalDate D11 = LocalDate.of(2026, 4, 11);

  @Test
  @DisplayName("前の不足は、日付 8 桁と本数の組をコンマでつないだ文字になり、読み戻せる")
  void roundTrips() {
    var gaps = List.of(new ShortageGap(D10, 30), new ShortageGap(D11, 5));

    var text = ShortageQuery.encode(gaps);

    assertThat(text).isEqualTo("20260410:30,20260411:5");
    var parsed = ShortageQuery.parse("BA001", "BA001", text, 100);
    assertThat(parsed.isValid()).isTrue();
    assertThat(parsed.gaps()).isEqualTo(gaps);
  }

  @Test
  @DisplayName("不足がなかったときの空の値は、正しい（不足なし）。値そのものがないときは、ない")
  void distinguishesEmptyFromMissing() {
    assertThat(ShortageQuery.parse("BA001", "BA001", "", 50).isValid()).isTrue();
    assertThat(ShortageQuery.parse("BA001", "BA001", "", 50).gaps()).isEmpty();
    var missing = ShortageQuery.parse("BA001", null, null, 0);
    assertThat(missing.isValid()).isFalse();
    assertThat(missing.reason()).isEqualTo(ShortageQuery.MISSING);
    assertThat(ShortageQuery.parse("BA001", "BA001", null, 20).reason())
        .isEqualTo(ShortageQuery.MISSING);
  }

  @Test
  @DisplayName("形が外れたものは invalid にする。日付、本数、単品コード、組の数、全長")
  void rejectsBadShapes() {
    assertThat(invalid("BA001", "BA001", "2026041:30")).isTrue();
    assertThat(invalid("BA001", "BA001", "20261310:30")).isTrue();
    assertThat(invalid("BA001", "BA001", "20260410:0")).isTrue();
    assertThat(invalid("BA001", "BA001", "20260410:12345678")).isTrue();
    assertThat(invalid("BA001", "BA001", "20260410:x")).isTrue();
    assertThat(invalid("BA001", "BA001", "20260410:3,")).isTrue();
    assertThat(invalid("BA001", "KA001", "20260410:3")).isTrue();
    assertThat(ShortageQuery.parse("BA001", "BA001", "20260410:3", 4_097).reason())
        .isEqualTo(ShortageQuery.INVALID);
    assertThat(ShortageQuery.parse("BA001", "BA001", "20260410:3", 4_096).isValid()).isTrue();
  }

  @Test
  @DisplayName("90 組までは読め、91 組は invalid")
  void limitsPairs() {
    assertThat(ShortageQuery.parse("BA001", "BA001", pairs(90), 100).isValid()).isTrue();
    assertThat(ShortageQuery.parse("BA001", "BA001", pairs(91), 100).isValid()).isFalse();
  }

  @Test
  @DisplayName("新しく生じた不足と増えた不足だけを示し、もとからあった不足と減った不足は示さない")
  void findsNewShortages() {
    var before = List.of(new ShortageGap(D10, 30), new ShortageGap(D11, 10));
    var after =
        List.of(
            new ShortageGap(D10, 50),
            new ShortageGap(D11, 10),
            new ShortageGap(LocalDate.of(2026, 4, 12), 7));

    assertThat(ShortageQuery.newShortages(before, after))
        .containsExactly(new ShortageGap(D10, 20), new ShortageGap(LocalDate.of(2026, 4, 12), 7));
    assertThat(ShortageQuery.newShortages(after, before)).isEmpty();
    assertThat(ShortageQuery.newShortages(before, before)).isEmpty();
  }

  private static boolean invalid(String expected, String item, String pairs) {
    return !ShortageQuery.parse(expected, item, pairs, 100).isValid();
  }

  private static String pairs(int count) {
    var parts = new ArrayList<String>();
    for (var i = 0; i < count; i++) {
      parts.add(LocalDate.of(2026, 4, 1).plusDays(i).toString().replace("-", "") + ":1");
    }
    return String.join(",", parts);
  }
}
