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

  private void reopen() {
    dataSource = DatabaseFile.dataSource(varDir);
    JdbcClient client = JdbcClient.create(dataSource);
    accounts = new JdbcStaffAccountRepository(client);
    sessions = new JdbcStaffSessionRepository(client);
  }
}
