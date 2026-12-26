package com.bouquet.testing;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.jdbc.datasource.DelegatingDataSource;

/** データベースへの接続を包み、動かした命令の数を数えます（NFR1.4 の確かめに使います）。 */
public final class QueryCounter implements BeanPostProcessor {

  private final AtomicInteger executed = new AtomicInteger();

  /** 処理を動かし、その間に動いた命令の数を返します。 */
  public int countDuring(Runnable action) {
    int before = executed.get();
    action.run();
    return executed.get() - before;
  }

  @Override
  public Object postProcessAfterInitialization(Object bean, String beanName) {
    return bean instanceof DataSource dataSource ? new CountingDataSource(dataSource) : bean;
  }

  private final class CountingDataSource extends DelegatingDataSource {

    CountingDataSource(DataSource target) {
      super(target);
    }

    @Override
    public Connection getConnection() throws SQLException {
      return counting(Connection.class, super.getConnection());
    }
  }

  private <T> T counting(Class<T> type, T target) {
    return type.cast(
        Proxy.newProxyInstance(
            QueryCounter.class.getClassLoader(),
            new Class<?>[] {type},
            (proxy, method, arguments) -> {
              if (target instanceof Statement && method.getName().startsWith("execute")) {
                executed.incrementAndGet();
              }
              try {
                return wrapStatement(method.invoke(target, arguments));
              } catch (InvocationTargetException e) {
                throw e.getCause();
              }
            }));
  }

  private Object wrapStatement(Object result) {
    return switch (result) {
      case CallableStatement statement -> counting(CallableStatement.class, statement);
      case PreparedStatement statement -> counting(PreparedStatement.class, statement);
      case Statement statement -> counting(Statement.class, statement);
      case null, default -> result;
    };
  }
}
