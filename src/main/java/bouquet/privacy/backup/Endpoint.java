package bouquet.privacy.backup;

import bouquet.shared.database.DatabaseSettings;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

/** pg_dump などに渡す、保存場所のつなぎ先。パスワードは環境の値（PGPASSWORD）にだけ入れ、文字にしても出さない。 */
record Endpoint(String host, int port, String database, String user, String password) {
  static Endpoint of(DatabaseSettings settings) {
    var uri = URI.create(settings.url().substring("jdbc:".length()));
    var database = uri.getPath().startsWith("/") ? uri.getPath().substring(1) : uri.getPath();
    return new Endpoint(
        uri.getHost(),
        uri.getPort() < 0 ? 5432 : uri.getPort(),
        database,
        settings.username(),
        settings.password());
  }

  /** 外の命令の環境の値。 */
  Map<String, String> environment() {
    var values = new LinkedHashMap<String, String>();
    values.put("PGHOST", host);
    values.put("PGPORT", Integer.toString(port));
    values.put("PGUSER", user);
    values.put("PGDATABASE", database);
    values.put("PGPASSWORD", password);
    return values;
  }

  /** 直接のつなぎ用の JDBC の場所。 */
  String jdbcUrl() {
    return "jdbc:postgresql://%s:%d/%s".formatted(host, port, database);
  }

  @Override
  public String toString() {
    return "Endpoint[user=" + user + "]";
  }
}
