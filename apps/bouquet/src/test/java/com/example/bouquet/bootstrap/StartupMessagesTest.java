package com.example.bouquet.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.server.PortInUseException;

@Tag("u1")
@DisplayName("起動できない理由の文")
class StartupMessagesTest {

  @Test
  @DisplayName("番号が使われていれば、番号と、変え方を示す")
  void explainsPortInUse() {
    assertThat(explain(new PortInUseException(8123)))
        .isEqualTo("8123 番は、ほかのソフトが使っています。環境変数 BOUQUET_PORT で、別の番号に変えられます。");
  }

  @Test
  @DisplayName("ほかがデータのファイルを開いていれば、アプリを止めるように示す")
  void explainsLockedFile() {
    assertThat(explain(new SQLException("目印の値", "90020", 90020)))
        .isEqualTo("データのファイルを、ほかのアプリが開いています。アプリを止めてから動かしてください。");
  }

  @Test
  @DisplayName("ファイルを開けなければ、置き場所の変え方を示し、例外の文は出さない")
  void explainsUnreadableFile() {
    assertThat(explain(new SQLException("目印の値", "90028", 90028)))
        .isEqualTo("データのファイルを開けません。環境変数 BOUQUET_VAR_DIR の置き場所と、その権限を確かめてください。");
  }

  @Test
  @DisplayName("アプリが決めた文は、そのまま示す")
  void showsOwnMessage() {
    assertThat(explain(new StartupProblem("作り直してください。"))).isEqualTo("作り直してください。");
  }

  @Test
  @DisplayName("ほかの理由は、例外の文を出さずに、確かめることを示す")
  void hidesUnknownMessage() {
    assertThat(explain(new IllegalStateException("目印の値")))
        .isEqualTo("環境変数 BOUQUET_PORT と BOUQUET_VAR_DIR の値を確かめてください。くわしくは、動作の記録を見てください。");
  }

  /** 起動の途中の例外は、枠組みが包んで渡す。 */
  private static String explain(Exception cause) {
    return StartupMessages.explain(
        new IllegalStateException("外側", new IllegalStateException("内側", cause)));
  }
}
