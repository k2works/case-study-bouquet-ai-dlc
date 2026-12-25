package bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.database.BusyException;
import java.sql.SQLException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.transaction.CannotCreateTransactionException;

@Tag("u6")
@DisplayName("待ちきれなかった失敗の原因の分け方（NFR1.31、NFR7.24 から NFR7.28）")
class BusyFailuresTest {
  @Test
  @DisplayName("門の待ちは gate、取引や接続を取れない失敗は connection")
  void gateAndConnection() {
    assertThat(BusyFailures.causeOf(new BusyException("満席"))).isEqualTo("gate");
    assertThat(BusyFailures.causeOf(new CannotCreateTransactionException("つなげない")))
        .isEqualTo("connection");
    assertThat(BusyFailures.causeOf(new CannotGetJdbcConnectionException("つなげない")))
        .isEqualTo("connection");
  }

  @ParameterizedTest(name = "状態 {0} は {1}")
  @CsvSource({"55P03, lock", "40P01, deadlock", "08006, connection", "08001, connection"})
  @DisplayName("保存場所の状態の番号から、押さえの待ち、行き詰まり、接続を分ける。入れ子の原因も見る")
  void sqlStates(String state, String cause) {
    var failure = new DataAccessResourceFailureException("失敗", new SQLException("x", state));

    assertThat(BusyFailures.causeOf(failure)).isEqualTo(cause);
    assertThat(BusyFailures.causeOf(new RuntimeException("包む", failure))).isEqualTo(cause);
  }

  @Test
  @DisplayName("ほかの失敗は、待ちきれなかった失敗にしない")
  void otherFailures() {
    assertThat(BusyFailures.causeOf(new IllegalStateException("内部"))).isNull();
    assertThat(BusyFailures.causeOf(new RuntimeException(new SQLException("x", "23505")))).isNull();
    assertThat(BusyFailures.causeOf(new RuntimeException(new SQLException("状態なし")))).isNull();
    assertThat(BusyFailures.LOCK_TIMEOUT).isEqualTo("lock-timeout");
  }
}
