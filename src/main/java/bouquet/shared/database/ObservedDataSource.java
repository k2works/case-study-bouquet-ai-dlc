package bouquet.shared.database;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.springframework.jdbc.datasource.DelegatingDataSource;

/**
 * 問い合わせの時間を測るつなぎ（NFR10.6）。
 *
 * <p>SQL の初めに置いた名前（例: catalog.findItem）だけを知らせる。SQL の文と値は渡さない。
 */
public class ObservedDataSource extends DelegatingDataSource {
  private static final Pattern NAME = Pattern.compile("^\\s*/\\*\\s*([A-Za-z.]+)\\s*\\*/");
  private static final String NO_NAME = "名前のない問い合わせ";

  private final BiConsumer<String, Duration> observer;

  /**
   * @param observer 問い合わせの名前と、かかった時間を受け取る。失敗した問い合わせも知らせる
   */
  public ObservedDataSource(DataSource target, BiConsumer<String, Duration> observer) {
    super(target);
    this.observer = observer;
  }

  @Override
  public Connection getConnection() throws SQLException {
    return observe(obtainTargetDataSource().getConnection());
  }

  @Override
  public Connection getConnection(String username, String password) throws SQLException {
    return observe(obtainTargetDataSource().getConnection(username, password));
  }

  private Connection observe(Connection connection) {
    return proxy(
        Connection.class,
        (proxy, method, arguments) -> {
          var result = invoke(connection, method, arguments);
          if (result instanceof PreparedStatement statement) {
            return observe(PreparedStatement.class, statement, nameOf((String) arguments[0]));
          }
          return result instanceof Statement statement
              ? observe(Statement.class, statement, null)
              : result;
        });
  }

  private <T extends Statement> T observe(Class<T> type, T statement, String preparedName) {
    return proxy(
        type,
        (proxy, method, arguments) -> {
          if (!method.getName().startsWith("execute")) {
            return invoke(statement, method, arguments);
          }
          var hasSql = arguments != null && arguments[0] instanceof String;
          var name = hasSql ? nameOf((String) arguments[0]) : preparedName;
          var start = System.nanoTime();
          try {
            return invoke(statement, method, arguments);
          } finally {
            observer.accept(
                name == null ? NO_NAME : name, Duration.ofNanos(System.nanoTime() - start));
          }
        });
  }

  private static String nameOf(String sql) {
    var matcher = NAME.matcher(sql);
    return matcher.find() ? matcher.group(1) : NO_NAME;
  }

  private static Object invoke(Object target, java.lang.reflect.Method method, Object[] arguments)
      throws Throwable {
    try {
      return method.invoke(target, arguments);
    } catch (InvocationTargetException e) {
      throw e.getCause();
    }
  }

  private static <T> T proxy(Class<T> type, InvocationHandler handler) {
    return type.cast(
        Proxy.newProxyInstance(
            ObservedDataSource.class.getClassLoader(), new Class<?>[] {type}, handler));
  }
}
