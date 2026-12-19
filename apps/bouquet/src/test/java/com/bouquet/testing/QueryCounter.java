package com.bouquet.testing;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Locale;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.jdbc.datasource.DelegatingDataSource;

/** データベースへの接続を包み、動かした命令の数を数えます（NFR1.4、NFR1.8 の確かめに使います）。 */
public final class QueryCounter implements BeanPostProcessor {

  private static final Pattern WRITE =
      Pattern.compile("\\b(insert into|update|delete from)\\s+\\w+\\.");

  private final AtomicInteger executed = new AtomicInteger();
  private final Queue<String> written = new ConcurrentLinkedQueue<>();

  /** 処理を動かし、その間に動いた命令の数を返します。 */
  public int countDuring(Runnable action) {
    int before = executed.get();
    action.run();
    return executed.get() - before;
  }

  /** 処理を動かし、その間に動いた、書き込みの命令だけを返します。値は入りません。 */
  public List<String> writesDuring(Runnable action) {
    written.clear();
    action.run();
    return List.copyOf(written);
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
      return counting(Connection.class, super.getConnection(), "");
    }
  }

  /** 命令を数える形に包みます。sql は、先に用意した命令の文章です。なければ空です。 */
  private <T> T counting(Class<T> type, T target, String sql) {
    return type.cast(
        Proxy.newProxyInstance(
            QueryCounter.class.getClassLoader(),
            new Class<?>[] {type},
            (proxy, method, arguments) -> {
              String givenSql = firstText(arguments, sql);
              if (target instanceof Statement && method.getName().startsWith("execute")) {
                record(givenSql);
              }
              try {
                return wrapStatement(method.invoke(target, arguments), givenSql);
              } catch (InvocationTargetException e) {
                throw e.getCause();
              }
            }));
  }

  private void record(String sql) {
    executed.incrementAndGet();
    if (WRITE.matcher(sql.replace("\"", "").toLowerCase(Locale.ROOT)).find()) {
      written.add(sql);
    }
  }

  private static String firstText(Object[] arguments, String otherwise) {
    return arguments != null && arguments.length > 0 && arguments[0] instanceof String text
        ? text
        : otherwise;
  }

  private Object wrapStatement(Object result, String sql) {
    return switch (result) {
      case CallableStatement statement -> counting(CallableStatement.class, statement, sql);
      case PreparedStatement statement -> counting(PreparedStatement.class, statement, sql);
      case Statement statement -> counting(Statement.class, statement, sql);
      case null, default -> result;
    };
  }
}
