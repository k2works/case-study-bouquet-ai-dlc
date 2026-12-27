package bouquet.shared.database;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u1")
@DisplayName("保存場所のつなぎ方（使い手の名前の決め方）")
class DatabasePropertiesTest {
  private static DatabaseProperties with(DatabaseProperties.User user, String login) {
    return new DatabaseProperties(
        "jdbc:postgresql://db/bouquet",
        user,
        login,
        "app-secret",
        "owner-secret",
        Duration.ZERO,
        true);
  }

  @Test
  @DisplayName("名前を指定しなければ、役目で決まる使い手の名前と、そのパスワードを使う")
  void usesRoleNamesByDefault() {
    assertThat(with(DatabaseProperties.User.APP, "").settings())
        .isEqualTo(
            new DatabaseSettings(
                "jdbc:postgresql://db/bouquet", DatabaseSettings.APP, "app-secret"));
    assertThat(with(DatabaseProperties.User.OWNER, "").settings().username())
        .isEqualTo(DatabaseSettings.OWNER);
    assertThat(with(DatabaseProperties.User.OWNER, "").settings().password())
        .isEqualTo("owner-secret");
  }

  @Test
  @DisplayName("名前を指定したときは、役目にかかわらず、その名前を使う（パスワードは役目のまま）")
  void usesGivenLogin() {
    var settings = with(DatabaseProperties.User.OWNER, "u123abc").settings();

    assertThat(settings.username()).isEqualTo("u123abc");
    assertThat(settings.password()).isEqualTo("owner-secret");
  }
}
