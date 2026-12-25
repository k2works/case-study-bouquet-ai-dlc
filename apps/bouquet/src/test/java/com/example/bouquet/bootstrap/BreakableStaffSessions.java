package com.example.bouquet.bootstrap;

import com.example.bouquet.staffaccess.domain.StaffSession;
import com.example.bouquet.staffaccess.domain.StaffSessionRepository;
import com.example.bouquet.staffaccess.infrastructure.JdbcStaffSessionRepository;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 決めたときだけ、ログイン中の状態の保存か人ごとの削除で失敗する保存先。ほかは本物の保存先に任せる。 */
final class BreakableStaffSessions implements StaffSessionRepository {

  private final StaffSessionRepository delegate;
  volatile boolean addBroken;
  volatile boolean deleteByLoginNameBroken;

  BreakableStaffSessions(StaffSessionRepository delegate) {
    this.delegate = delegate;
  }

  @Override
  public Optional<StaffSession> find(String sessionHash) {
    return delegate.find(sessionHash);
  }

  @Override
  public void add(StaffSession session) {
    if (addBroken) {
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
    if (deleteByLoginNameBroken) {
      throw new IllegalStateException("試験のために削除で失敗する");
    }
    return delegate.deleteByLoginName(loginName);
  }

  /** 管理用のコマンドの組み立てで、ログイン中の状態の保存先だけを、失敗できるものに替える。 */
  @Configuration
  @Import(CommandConfiguration.class)
  static class InCommandConfiguration {

    @Bean
    @Primary
    BreakableStaffSessions breakableStaffSessions(JdbcClient client) {
      return new BreakableStaffSessions(new JdbcStaffSessionRepository(client));
    }
  }
}
