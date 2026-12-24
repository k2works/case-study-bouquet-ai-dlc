package bouquet.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.shared.database.BusyException;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u5")
@DisplayName("パスワードの確かめの枠（担当者 2、得意先 6。NFR1.27、NFR4.10、NFR7.14、NFR7.19）")
class PasswordsTest {

  @Test
  @DisplayName("枠の数は、担当者 2、得意先 6")
  void hasSeparateSlots() {
    assertThat(Passwords.STAFF_VERIFY).isEqualTo(2);
    assertThat(Passwords.CUSTOMER_VERIFY).isEqualTo(6);
  }

  @Test
  @DisplayName("担当者の 3 件目は、枠が空くまで待ち、待ちきれなければ BusyException になる")
  void thirdStaffVerificationWaitsAndTimesOut() throws Exception {
    var passwords = new Passwords(Duration.ofMillis(200));
    var holding = new CountDownLatch(Passwords.STAFF_VERIFY);
    var release = new CountDownLatch(1);
    try (var pool = Executors.newFixedThreadPool(Passwords.STAFF_VERIFY)) {
      for (var i = 0; i < Passwords.STAFF_VERIFY; i++) {
        pool.execute(() ->
            passwords.runForStaff(() -> {
              holding.countDown();
              await(release);
              return true;
            }));
      }
      assertThat(holding.await(5, TimeUnit.SECONDS)).isTrue();

      assertThatThrownBy(() -> passwords.runForStaff(() -> true)).isInstanceOf(BusyException.class);
      release.countDown();
    }
  }

  @Test
  @DisplayName("得意先の確かめは、担当者の枠を使わない")
  void customerVerificationDoesNotUseStaffSlots() throws Exception {
    var passwords = new Passwords(Duration.ofMillis(200));
    var holding = new CountDownLatch(Passwords.STAFF_VERIFY);
    var release = new CountDownLatch(1);
    try (var pool = Executors.newFixedThreadPool(Passwords.STAFF_VERIFY)) {
      for (var i = 0; i < Passwords.STAFF_VERIFY; i++) {
        pool.execute(() ->
            passwords.runForStaff(() -> {
              holding.countDown();
              await(release);
              return true;
            }));
      }
      assertThat(holding.await(5, TimeUnit.SECONDS)).isTrue();

      assertThat(passwords.runForCustomer(() -> "done")).isEqualTo("done");
      release.countDown();
    }
  }

  @Test
  @DisplayName("担当者の確かめは、得意先の枠を使わない。得意先の枠は 7 件目で待ちきれる")
  void customerSlotsAreSix() throws Exception {
    var passwords = new Passwords(Duration.ofMillis(200));
    var holding = new CountDownLatch(Passwords.CUSTOMER_VERIFY);
    var release = new CountDownLatch(1);
    try (var pool = Executors.newFixedThreadPool(Passwords.CUSTOMER_VERIFY)) {
      for (var i = 0; i < Passwords.CUSTOMER_VERIFY; i++) {
        pool.execute(() ->
            passwords.runForCustomer(() -> {
              holding.countDown();
              await(release);
              return true;
            }));
      }
      assertThat(holding.await(5, TimeUnit.SECONDS)).isTrue();

      assertThat(passwords.runForStaff(() -> "done")).isEqualTo("done");
      assertThatThrownBy(() -> passwords.runForCustomer(() -> true))
          .isInstanceOf(BusyException.class);
      release.countDown();
    }
  }

  @Test
  @DisplayName("確かめと作り直しの手間は変えない（反復 7、19,456 KiB、並列 1）")
  void keepsPasswordCost() {
    var passwords = new Passwords();
    var secret = new bouquet.shared.Secret("春の花束をつくる花屋です");

    var proof = passwords.prove(secret);

    assertThat(proof).startsWith("$argon2id$v=19$m=19456,t=7,p=1$");
    assertThat(passwords.matches(secret, proof)).isTrue();
  }

  private static void await(CountDownLatch latch) {
    try {
      latch.await(10, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}
