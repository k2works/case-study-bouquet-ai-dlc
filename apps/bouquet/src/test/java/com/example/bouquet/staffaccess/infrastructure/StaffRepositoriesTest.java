package com.example.bouquet.staffaccess.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.bouquet.bootstrap.DatabaseFile;
import com.example.bouquet.bootstrap.DatabaseSchema;
import com.example.bouquet.staffaccess.domain.StaffAccount;
import com.example.bouquet.staffaccess.domain.StaffAccountRepository;
import com.example.bouquet.staffaccess.domain.StaffSession;
import com.example.bouquet.staffaccess.domain.StaffSessionRepository;
import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;

@Tag("u1")
@DisplayName("スタッフとログイン中の状態の保存")
class StaffRepositoriesTest {

  private static final StaffAccount HANAKO = new StaffAccount("hanako", "架空 花子", "変換した値", true);
  private static final OffsetDateTime NOON = OffsetDateTime.parse("2026-12-19T12:00:00+09:00");

  @TempDir Path varDir;

  private HikariDataSource dataSource;
  private StaffAccountRepository accounts;
  private StaffSessionRepository sessions;

  @BeforeEach
  void open() {
    reopen();
    new DatabaseSchema(JdbcClient.create(dataSource)).prepare();
  }

  @AfterEach
  void close() {
    dataSource.close();
  }

  @Test
  @DisplayName("足したスタッフを、ファイルを開き直しても同じ内容で読める")
  void keepsAccountAfterReopen() {
    accounts.add(HANAKO);

    dataSource.close();
    reopen();

    assertThat(accounts.find("hanako")).contains(HANAKO);
  }

  @Test
  @DisplayName("登録のない名前と、大文字と小文字が違う名前は、見つからない")
  void distinguishesLoginNames() {
    accounts.add(HANAKO);

    assertThat(accounts.find("hanako")).isPresent();
    assertThat(accounts.find("Hanako")).isEmpty();
    assertThat(accounts.find("taro")).isEmpty();
  }

  @Test
  @DisplayName("同じログイン名を足すと例外になり、前の内容が残る")
  void refusesDuplicateLoginName() {
    accounts.add(HANAKO);

    assertThatThrownBy(() -> accounts.add(new StaffAccount("hanako", "別の人", "別の値", true)))
        .isInstanceOf(DuplicateKeyException.class);
    assertThat(accounts.find("hanako")).contains(HANAKO);
  }

  @Test
  @DisplayName("ログイン中の状態を読み、最後に操作した日時だけを進められる")
  void advancesLastOperatedAt() {
    accounts.add(HANAKO);
    sessions.add(new StaffSession("hash-1", "hanako", NOON));
    sessions.add(new StaffSession("hash-2", "hanako", NOON));

    sessions.updateLastOperatedAt("hash-1", NOON.plusMinutes(5));

    assertThat(sessions.find("hash-1"))
        .contains(new StaffSession("hash-1", "hanako", NOON.plusMinutes(5)));
    assertThat(sessions.find("hash-2")).contains(new StaffSession("hash-2", "hanako", NOON));
  }

  @Test
  @DisplayName("1 人分だけ消すことも、全員分を消すこともできる")
  void deletesSessions() {
    accounts.add(HANAKO);
    sessions.add(new StaffSession("hash-1", "hanako", NOON));
    sessions.add(new StaffSession("hash-2", "hanako", NOON));

    sessions.delete("hash-1");
    sessions.delete("ない印");

    assertThat(sessions.find("hash-1")).isEmpty();
    assertThat(sessions.find("hash-2")).isPresent();

    sessions.deleteAll();

    assertThat(sessions.find("hash-2")).isEmpty();
  }

  @Test
  @Tag("u7")
  @DisplayName("24 時間以上前の行だけを消し、30 分から 24 時間前の行は残す")
  void deletesOnlyStaleSessions() {
    accounts.add(HANAKO);
    sessions.add(new StaffSession("day-old", "hanako", NOON.minusHours(24)));
    sessions.add(new StaffSession("older", "hanako", NOON.minusHours(30)));
    sessions.add(new StaffSession("almost-day", "hanako", NOON.minusHours(24).plusSeconds(1)));
    sessions.add(new StaffSession("half-hour", "hanako", NOON.minusMinutes(30)));

    int deleted = sessions.deleteOlderThan(NOON.minusHours(24));

    assertThat(deleted).isEqualTo(2);
    assertThat(sessions.find("day-old")).isEmpty();
    assertThat(sessions.find("older")).isEmpty();
    assertThat(sessions.find("almost-day")).isPresent();
    assertThat(sessions.find("half-hour")).isPresent();
  }

  @Test
  @Tag("u7")
  @DisplayName("人ごとの削除は、その人の行だけを消し、ない名前は 0 件")
  void deletesSessionsOfOneStaff() {
    accounts.add(HANAKO);
    accounts.add(new StaffAccount("taro", "架空 太郎", "太郎の値", true));
    sessions.add(new StaffSession("hash-1", "hanako", NOON));
    sessions.add(new StaffSession("hash-2", "hanako", NOON));
    sessions.add(new StaffSession("hash-3", "taro", NOON));

    assertThat(sessions.deleteByLoginName("hanako")).isEqualTo(2);
    assertThat(sessions.deleteByLoginName("nobody")).isZero();

    assertThat(sessions.find("hash-1")).isEmpty();
    assertThat(sessions.find("hash-2")).isEmpty();
    assertThat(sessions.find("hash-3")).isPresent();
  }

  @Test
  @Tag("u7")
  @DisplayName("パスワードの再設定は値を置き換え、前の値が残らない。ない名前は 0 件")
  void replacesPasswordHash() {
    accounts.add(HANAKO);
    accounts.add(new StaffAccount("taro", "架空 太郎", "太郎の値", true));

    assertThat(accounts.updatePassword("hanako", "新しい値")).isEqualTo(1);
    assertThat(accounts.updatePassword("nobody", "新しい値")).isZero();

    assertThat(accounts.find("hanako")).contains(new StaffAccount("hanako", "架空 花子", "新しい値", true));
    assertThat(accounts.find("taro")).map(StaffAccount::passwordHash).contains("太郎の値");
    assertThat(
            JdbcClient.create(dataSource)
                .sql("SELECT COUNT(*) FROM staff_account WHERE password_hash = :hash")
                .param("hash", HANAKO.passwordHash())
                .query(Integer.class)
                .single())
        .isZero();
  }

  @Test
  @Tag("u7")
  @DisplayName("利用の停止は active を偽にし、ほかの人とほかの列は変えない。ない名前は 0 件")
  void deactivatesStaff() {
    accounts.add(HANAKO);
    accounts.add(new StaffAccount("taro", "架空 太郎", "太郎の値", true));

    assertThat(accounts.deactivate("hanako")).isEqualTo(1);
    assertThat(accounts.deactivate("hanako")).isEqualTo(1);
    assertThat(accounts.deactivate("nobody")).isZero();

    assertThat(accounts.find("hanako"))
        .contains(new StaffAccount("hanako", "架空 花子", "変換した値", false));
    assertThat(accounts.find("taro")).map(StaffAccount::active).contains(true);
  }

  @Test
  @Tag("u7")
  @DisplayName("値はすべて引数で渡し、SQL の形の名前でも問い合わせが変わらない")
  void passesValuesAsParameters() {
    String trick = "x' OR '1'='1";
    accounts.add(HANAKO);
    sessions.add(new StaffSession("hash-1", "hanako", NOON.minusHours(30)));

    assertThat(accounts.updatePassword(trick, "新しい値")).isZero();
    assertThat(accounts.deactivate(trick)).isZero();
    assertThat(sessions.deleteByLoginName(trick)).isZero();

    assertThat(accounts.find("hanako")).contains(HANAKO);
    assertThat(sessions.find("hash-1")).isPresent();
  }

  private void reopen() {
    dataSource = DatabaseFile.dataSource(varDir);
    JdbcClient client = JdbcClient.create(dataSource);
    accounts = new JdbcStaffAccountRepository(client);
    sessions = new JdbcStaffSessionRepository(client);
  }
}
