package com.bouquet.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.web.ReturnAddresses.Row;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** 戻り先を、決まった型から作り直し、ほかを捨てることを確かめます（BR10.6、NFR5.11）。 */
@Tag("u2")
class ReturnAddressesTest {

  private final ReturnAddresses returns =
      ReturnAddresses.of(
          "/login",
          new Row("GET /", "/"),
          new Row("GET /orders/new", "/orders/new?bouquetId={bouquetId}"),
          new Row("POST /orders/confirm", "/orders/new?bouquetId={bouquetId}"),
          new Row("GET /orders/{orderNumber}", "/orders/{orderNumber}"));

  @ParameterizedTest
  @ValueSource(strings = {"/", "/orders/new?bouquetId=3", "/orders/00012"})
  void 表にある戻り先だけを_番号を取り出して作り直す(String sent) {
    assertThat(returns.accept(sent).address()).isEqualTo(sent);
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(
      strings = {
        "",
        "https://example.com/",
        "//example.com/",
        "/\\example.com",
        "\\\\example.com",
        "/orders/new?bouquetId=3&next=//example.com",
        "/orders/new%3FbouquetId=3",
        "/orders/%30%31",
        "/orders/new?bouquetId=3\n",
        "/orders/new?bouquetId=３",
        "/orders/new?bouquetId=",
        "/orders/new",
        "/orders/confirm?bouquetId=3",
        "/orders/new?bouquetId=-1",
        "/staff/orders",
        "/login",
        "javascript:alert(1)"
      })
  void 表に合わない値は捨てる(String sent) {
    assertThat(returns.accept(sent)).isEqualTo(ReturnAddress.NONE);
  }

  @Test
  void 番号は_18_桁まで_全体は_200_文字までを受け付ける() {
    assertThat(returns.accept("/orders/" + "9".repeat(18)).isPresent()).isTrue();
    assertThat(returns.accept("/orders/" + "9".repeat(19)).isPresent()).isFalse();

    String name = "a".repeat(199);
    ReturnAddresses longName =
        ReturnAddresses.of("/login", new Row("/" + name, "/" + name), new Row("/b", "/b" + name));
    assertThat(longName.accept("/" + name).isPresent()).isTrue();
    assertThat(longName.accept("/b" + name).isPresent()).isFalse();
  }

  @ParameterizedTest
  @CsvSource({
    "GET /, 3, /",
    "GET /orders/new, 3, /orders/new?bouquetId=3",
    "POST /orders/confirm, 3, /orders/new?bouquetId=3",
    "GET /orders/00012, , /orders/00012",
    "GET /orders/new, , ''",
    "GET /orders/new, 3x, ''",
    "GET /orders/confirm, 3, ''",
    "GET /orders/kowareta, , ''",
    "GET /login, 3, ''"
  })
  void 開いた画面に合う行から戻り先を作る(String opened, String bouquetId, String expected) {
    assertThat(returns.after(opened, Map.of("bouquetId", orEmpty(bouquetId))::get).address())
        .isEqualTo(expected);
  }

  @Test
  void 作り直した番号を_名前で取り出せる() {
    ReturnAddress accepted = returns.accept("/orders/new?bouquetId=3");

    assertThat(accepted.number("bouquetId")).isEqualTo("3");
    assertThat(accepted.number("orderNumber")).isEmpty();
  }

  @Test
  void ログインの画面のアドレスに_戻り先を符号化して付ける() {
    ReturnAddress order = returns.accept("/orders/new?bouquetId=3");

    assertThat(returns.login(order, null))
        .isEqualTo("/login?return=%2Forders%2Fnew%3FbouquetId%3D3");
    assertThat(returns.login(order, LoginNotice.EXPIRED))
        .isEqualTo("/login?return=%2Forders%2Fnew%3FbouquetId%3D3&notice=expired");
    assertThat(returns.login(ReturnAddress.NONE, LoginNotice.LOGGED_OUT))
        .isEqualTo("/login?notice=logged-out");
    assertThat(returns.login(ReturnAddress.NONE, null)).isEqualTo("/login");
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "EXPIRED", "expired ", "<b>", "ログアウトしました。"})
  void 決まった_2_つのほかの知らせは無視する(String sent) {
    assertThat(LoginNotice.textOf(sent)).isNull();
    assertThat(LoginNotice.textOf("expired")).isEqualTo("時間がたったため、もう一度ログインしてください。");
    assertThat(LoginNotice.textOf("logged-out")).isEqualTo("ログアウトしました。");
  }

  private static String orEmpty(String value) {
    return value == null ? "" : value;
  }
}
