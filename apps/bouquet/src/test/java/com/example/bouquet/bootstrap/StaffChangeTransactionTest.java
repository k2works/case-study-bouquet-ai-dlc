package com.example.bouquet.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.bouquet.TestPasswords;
import com.example.bouquet.shared.SecretText;
import com.example.bouquet.staffaccess.application.RegistrationResult;
import com.example.bouquet.staffaccess.application.StaffAccess;
import com.example.bouquet.staffaccess.domain.StaffAccount;
import com.example.bouquet.staffaccess.domain.StaffAccountRepository;
import com.example.bouquet.staffaccess.domain.StaffSession;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

@Tag("u7")
@DisplayName("再設定と停止の書き込みのひとまとまり")
class StaffChangeTransactionTest {

  private static final OffsetDateTime TEN = OffsetDateTime.parse("2026-12-19T10:00:00+09:00");

  @TempDir Path varDir;

  private final String password = TestPasswords.random(12);
  private AnnotationConfigApplicationContext context;
  private StaffAccess staffAccess;
  private StaffAccountRepository accounts;
  private BreakableStaffSessions sessions;
  private StaffAccount before;

  @BeforeEach
  void openStorage() {
    context = StaffSeed.open(varDir, BreakableStaffSessions.InCommandConfiguration.class);
    staffAccess = context.getBean(StaffAccess.class);
    accounts = context.getBean(StaffAccountRepository.class);
    sessions = context.getBean(BreakableStaffSessions.class);
    staffAccess.registerStaff("hana", "架空 花", SecretText.of(password), TEN);
    sessions.add(new StaffSession("hash-1", "hana", TEN));
    before = accounts.find("hana").orElseThrow();
    sessions.deleteByLoginNameBroken = true;
  }

  @AfterEach
  void closeStorage() {
    context.close();
  }

  @Test
  @DisplayName("再設定でログイン中の状態を消せないと、パスワードも元のまま")
  void resetKeepsPasswordWhenDeletingFails() {
    assertThatThrownBy(
            () -> staffAccess.resetPassword("hana", SecretText.of(TestPasswords.random(12)), TEN))
        .isInstanceOf(IllegalStateException.class);

    assertThat(accounts.find("hana")).contains(before);
    assertThat(sessions.find("hash-1")).isPresent();
  }

  @Test
  @DisplayName("同じ名前の登録を 2 つ同時に流すと、1 つが Registered、もう 1 つが AlreadyExists（BR36.1）")
  void registersOnlyOneOfTwoAtOnce() throws Exception {
    CountDownLatch start = new CountDownLatch(1);
    try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
      List<Future<RegistrationResult>> results = new ArrayList<>();
      for (int i = 0; i < 2; i++) {
        String displayName = "架空 次郎 " + i;
        results.add(
            pool.submit(() -> {
              start.await();
              return staffAccess.registerStaff(
                  "jiro", displayName, SecretText.of(TestPasswords.random(12)), TEN);
            }));
      }
      start.countDown();
      List<RegistrationResult> answers = new ArrayList<>();
      for (Future<RegistrationResult> result : results) {
        answers.add(result.get(30, TimeUnit.SECONDS));
      }

      assertThat(answers)
          .containsExactlyInAnyOrder(
              new RegistrationResult.Registered(), new RegistrationResult.AlreadyExists());
    }
  }

  @Test
  @DisplayName("停止でログイン中の状態を消せないと、利用の状態も元のまま")
  void disableKeepsActiveWhenDeletingFails() {
    assertThatThrownBy(() -> staffAccess.disableStaff("hana"))
        .isInstanceOf(IllegalStateException.class);

    assertThat(accounts.find("hana")).contains(before);
    assertThat(sessions.find("hash-1")).isPresent();
  }
}
