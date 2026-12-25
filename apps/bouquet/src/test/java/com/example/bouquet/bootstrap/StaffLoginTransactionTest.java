package com.example.bouquet.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.bouquet.TestPasswords;
import com.example.bouquet.shared.SecretText;
import com.example.bouquet.staffaccess.application.LoginResult;
import com.example.bouquet.staffaccess.application.StaffAccess;
import com.example.bouquet.staffaccess.domain.StaffSession;
import com.example.bouquet.staffaccess.domain.StaffSessionRepository;
import com.example.bouquet.staffaccess.infrastructure.JdbcStaffSessionRepository;
import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Path;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;

@Tag("u7")
@DisplayName("ログインの書き込みのひとまとまり")
class StaffLoginTransactionTest {

  private static final OffsetDateTime TEN = OffsetDateTime.parse("2026-12-19T10:00:00+09:00");

  @TempDir Path varDir;

  private final String password = TestPasswords.random(12);
  private AnnotationConfigApplicationContext context;
  private StaffAccess staffAccess;
  private BreakableSessions sessions;

  @BeforeEach
  void openStorage() {
    context = StaffSeed.open(varDir, BreakableConfiguration.class);
    staffAccess = context.getBean(StaffAccess.class);
    sessions = context.getBean(BreakableSessions.class);
    staffAccess.registerStaff("hana", "架空 花", SecretText.of(password), TEN);
  }

  @AfterEach
  void closeStorage() {
    context.close();
  }

  @Test
  @DisplayName("ログイン中の状態を保存できないと例外になり、24 時間の片付けが戻り、失敗の数がそのまま残る")
  void keepsEverythingWhenSavingFails() {
    sessions.add(new StaffSession("day-old", "hana", TEN.minusHours(24)));
    String wrong = TestPasswords.random(12);
    for (int i = 0; i < 4; i++) {
      assertThat(login(wrong)).isEqualTo(new LoginResult.Rejected());
    }

    sessions.broken = true;
    assertThatThrownBy(() -> login(password)).isInstanceOf(IllegalStateException.class);
    sessions.broken = false;

    assertThat(sessions.find("day-old")).isPresent();
    assertThat(login(wrong)).isEqualTo(new LoginResult.Rejected());
    assertThat(login(password)).isEqualTo(new LoginResult.Suspended());
  }

  @Test
  @DisplayName("保存できたときは、24 時間操作のない行が消え、新しい行が残る")
  void removesStaleRowOnSuccess() {
    sessions.add(new StaffSession("day-old", "hana", TEN.minusHours(24)));

    assertThat(login(password)).isInstanceOf(LoginResult.LoggedIn.class);

    assertThat(sessions.find("day-old")).isEmpty();
    assertThat(
            context
                .getBean(JdbcClient.class)
                .sql("SELECT COUNT(*) FROM staff_session")
                .query(Integer.class)
                .single())
        .isEqualTo(1);
  }

  @Test
  @DisplayName("区切りの中の書き込み（24 時間の片付けとログイン中の状態の作成）は、20 回のうち 19 回以上が 100 ミリ秒以内")
  void writesWithinSectionQuickly() {
    TimingTransactions timing = context.getBean(TimingTransactions.class);
    for (int round = 0; round < 20; round++) {
      sessions.add(new StaffSession("day-old-" + round, "hana", TEN.minusHours(25)));
      assertThat(login(password)).isInstanceOf(LoginResult.LoggedIn.class);
    }

    assertThat(timing.elapsed).hasSize(20);
    assertThat(timing.elapsed)
        .filteredOn(elapsed -> elapsed.compareTo(Duration.ofMillis(100)) <= 0)
        .hasSizeGreaterThanOrEqualTo(19);
  }

  private LoginResult login(String secret) {
    return staffAccess.login("hana", SecretText.of(secret), TEN);
  }

  /** 管理用のコマンドの組み立てで、ログイン中の状態の保存先だけを、保存で失敗できるものに替える。 */
  @Configuration
  @Import(CommandConfiguration.class)
  static class BreakableConfiguration {

    @Bean
    @Primary
    BreakableSessions breakableSessions(JdbcClient client) {
      return new BreakableSessions(new JdbcStaffSessionRepository(client));
    }

    @Bean
    @Primary
    TimingTransactions timingTransactions(HikariDataSource dataSource) {
      return new TimingTransactions(new DataSourceTransactionManager(dataSource));
    }
  }

  /** ひとまとまりを始めてから終えるまでの時間を残す。区切りの中の書き込みの時間になる（NFR1.22）。 */
  static final class TimingTransactions implements PlatformTransactionManager {
    private final PlatformTransactionManager delegate;
    private final Map<TransactionStatus, Long> started = new ConcurrentHashMap<>();
    private final List<Duration> elapsed = new CopyOnWriteArrayList<>();

    TimingTransactions(PlatformTransactionManager delegate) {
      this.delegate = delegate;
    }

    @Override
    public TransactionStatus getTransaction(TransactionDefinition definition) {
      long start = System.nanoTime();
      TransactionStatus status = delegate.getTransaction(definition);
      started.put(status, start);
      return status;
    }

    @Override
    public void commit(TransactionStatus status) {
      delegate.commit(status);
      record(status);
    }

    @Override
    public void rollback(TransactionStatus status) {
      delegate.rollback(status);
      record(status);
    }

    private void record(TransactionStatus status) {
      Long start = started.remove(status);
      if (start != null) {
        elapsed.add(Duration.ofNanos(System.nanoTime() - start));
      }
    }
  }

  /** 決めたときだけ、ログイン中の状態の保存で失敗する保存先。 */
  static final class BreakableSessions implements StaffSessionRepository {
    private final StaffSessionRepository delegate;
    private volatile boolean broken;

    BreakableSessions(StaffSessionRepository delegate) {
      this.delegate = delegate;
    }

    @Override
    public Optional<StaffSession> find(String sessionHash) {
      return delegate.find(sessionHash);
    }

    @Override
    public void add(StaffSession session) {
      if (broken) {
        throw new IllegalStateException("試験のために保存で失敗する");
      }
      delegate.add(session);
    }

    @Override
    public void updateLastOperatedAt(String sessionHash, OffsetDateTime lastOperatedAt) {
      delegate.updateLastOperatedAt(sessionHash, lastOperatedAt);
    }

    @Override
    public void delete(String sessionHash) {
      delegate.delete(sessionHash);
    }

    @Override
    public void deleteAll() {
      delegate.deleteAll();
    }

    @Override
    public int deleteOlderThan(OffsetDateTime threshold) {
      return delegate.deleteOlderThan(threshold);
    }

    @Override
    public int deleteByLoginName(String loginName) {
      return delegate.deleteByLoginName(loginName);
    }
  }
}
