package com.bouquet.testing;

import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.PortBinding;
import com.github.dockerjava.api.model.Ports;
import java.util.Map;
import java.util.UUID;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** テスト用の PostgreSQL を用意します。版は開発用と同じもの（gradle.properties）で、127.0.0.1 だけに結び付けます。 */
public final class TestPostgres {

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
        container.getPassword());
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
