package com.bouquet.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.screen.AccountsScreen;
import com.bouquet.accounts.screen.Credentials;
import com.bouquet.accounts.screen.LoginTicket;
import com.bouquet.shared.DemoLogin;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;

/** デモ起動で作る架空のデータと、ログイン画面の初期入力を確かめます。 */
@Tag("u9")
@ActiveProfiles(profiles = "demo", inheritProfiles = true)
class DemoDataTest extends DatabaseTest {

  @Autowired private DemoData demoData;
  @Autowired private DemoLogin demoLogin;
  @Autowired private AccountsScreen accounts;

  @Test
  void 架空の商品と在庫と受注を作る() {
    demoData.run(null);

    assertThat(countOf("catalog.item")).isGreaterThanOrEqualTo(5);
    assertThat(countOf("catalog.bouquet")).isGreaterThanOrEqualTo(3);
    assertThat(countOf("inventory.stock_lot")).isGreaterThan(0);
    assertThat(countOf("ordering.customer_order")).isGreaterThanOrEqualTo(4);
  }

  @Test
  void 全役割の架空のスタッフで_初期入力のパスワードでログインできる() {
    demoData.run(null);

    Result<LoginTicket> result =
        accounts.loginStaff(
            SessionToken.NONE, new Credentials(demoLogin.email(), demoLogin.password()));

    assertThat(result).isInstanceOf(Result.Ok.class);
  }

  @Test
  void 架空の得意先で_初期入力のパスワードでログインできる() {
    demoData.run(null);

    Result<LoginTicket> result =
        accounts.loginCustomer(
            SessionToken.NONE,
            new Credentials(demoLogin.customerEmail(), demoLogin.customerPassword()));

    assertThat(result).isInstanceOf(Result.Ok.class);
  }

  @Test
  void お客様のログイン画面に_ログイン名とパスワードが入っている() throws IOException, InterruptedException {
    String page = get("/login");

    assertThat(page)
        .contains("value=\"" + demoLogin.customerEmail() + "\"")
        .contains("value=\"" + demoLogin.customerPassword() + "\"");
  }

  @Test
  void 何回動かしても_同じ件数から始まる() {
    demoData.run(null);
    int items = countOf("catalog.item");
    int orders = countOf("ordering.customer_order");

    demoData.run(null);

    assertThat(countOf("catalog.item")).isEqualTo(items);
    assertThat(countOf("ordering.customer_order")).isEqualTo(orders);
    assertThat(countOf("accounts.staff_member")).isEqualTo(1);
  }

  @Test
  void ログイン画面に_ログイン名とパスワードが入っている() throws IOException, InterruptedException {
    String page = get("/staff/login");

    assertThat(page)
        .contains("value=\"" + demoLogin.email() + "\"")
        .contains("value=\"" + demoLogin.password() + "\"");
  }

  private String get(String path) throws IOException, InterruptedException {
    HttpResponse<String> response =
        HttpClient.newHttpClient()
            .send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    return response.body();
  }
}
