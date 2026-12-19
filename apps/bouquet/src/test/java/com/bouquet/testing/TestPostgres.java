package com.bouquet.testing;

import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.PortBinding;
import com.github.dockerjava.api.model.Ports;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** テスト用の PostgreSQL を用意します。版は開発用と同じもの（gradle.properties）で、127.0.0.1 だけに結び付けます。 */
public final class TestPostgres {

  /** ログインの失敗の記録に使う鍵の設定の名前です。 */
  public static final String LOGIN_FAILURE_KEY_SETTING = "BOUQUET_LOGIN_FAILURE_KEY";

  /** テスト用の鍵です。実行のたびに作り、どこにも出しません。 */
  public static final String LOGIN_FAILURE_KEY = newKey();

  private static final int POSTGRES_PORT = 5432;

  private TestPostgres() {}

  /** 空いているポートを使う、新しい入れ物を作ります。まだ動かしません。 */
  public static PostgreSQLContainer create() {
    return boundTo(Ports.Binding.bindIp("127.0.0.1"));
  }

  /** 決まったポートを使う、新しい入れ物を作ります。止めて動かし直しても、同じ場所でつながります。 */
  public static PostgreSQLContainer createOnPort(int port) {
    return boundTo(Ports.Binding.bindIpAndPort("127.0.0.1", port));
  }

  /** アプリがこの入れ物につなぐための設定です。 */
  public static Map<String, Object> settingsFor(PostgreSQLContainer container) {
    return Map.of(
        "spring.datasource.url",
        "jdbc:postgresql://127.0.0.1:%d/%s"
            .formatted(container.getMappedPort(POSTGRES_PORT), container.getDatabaseName()),
        "spring.datasource.username",
        container.getUsername(),
        "spring.datasource.password",
        container.getPassword(),
        LOGIN_FAILURE_KEY_SETTING,
        LOGIN_FAILURE_KEY);
  }

  private static String newKey() {
    byte[] bytes = new byte[32];
    new SecureRandom().nextBytes(bytes);
    return Base64.getEncoder().encodeToString(bytes);
  }

  private static PostgreSQLContainer boundTo(Ports.Binding binding) {
    return new PostgreSQLContainer(
            DockerImageName.parse(System.getProperty("bouquet.postgres.image"))
                .asCompatibleSubstituteFor("postgres"))
        .withDatabaseName("bouquet")
        .withUsername("bouquet")
        .withPassword(UUID.randomUUID().toString())
        .withCreateContainerCmdModifier(command ->
            command
                .getHostConfig()
                .withPortBindings(new PortBinding(binding, new ExposedPort(POSTGRES_PORT))));
  }
}
