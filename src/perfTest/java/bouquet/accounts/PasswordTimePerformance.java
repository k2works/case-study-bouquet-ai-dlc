package bouquet.accounts;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.Secret;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u1")
@DisplayName("パスワードの確かめの時間（NFR1.4、NFR4.1）")
class PasswordTimePerformance {

  @Test
  @DisplayName("1 回の確かめは、100 から 300 ミリ秒で終わる")
  void takesExpectedTime() {
    var passwords = new Passwords();
    var password = new Secret("春の 花束を つくる花屋");
    var proof = passwords.prove(password);
    IntStream.range(0, 10).forEach(i -> passwords.matches(password, proof));

    var times =
        IntStream.range(0, 20)
            .mapToLong(i -> {
              var start = System.nanoTime();
              passwords.matches(password, proof);
              return (System.nanoTime() - start) / 1_000_000;
            })
            .sorted()
            .toArray();

    System.out.printf("パスワードの確かめ: 中央 %d ミリ秒、最大 %d ミリ秒%n", times[10], times[19]);
    assertThat(times[10]).isBetween(100L, 300L);
  }
}
