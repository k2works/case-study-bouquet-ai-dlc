package com.bouquet.ordering.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bouquet.accounts.screen.AccountsScreen;
import com.bouquet.accounts.screen.Credentials;
import com.bouquet.ordering.parts.ErasedCustomer;
import com.bouquet.ordering.parts.PersonalDataErasure;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.ErasureScenes;
import com.bouquet.testing.HeldChange;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestClock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 会員の個人情報の消去を確かめます（BR33.1〜BR33.3、NFR7.4、NFR7.5、NFR8.59、NFR9.8）。
 *
 * <p>今日は 2026 年 12 月 21 日です。氏名、電話番号、住所、メッセージは、例用の値だけを使います。
 */
@Tag("u7")
class CustomerErasureTest extends DatabaseTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 21);

  @Autowired private PersonalDataErasure erasure;
  @Autowired private AccountsScreen accounts;
  @Autowired private TestAccounts testAccounts;

  private ErasureScenes scenes;
  private Credentials taro;
  private long taroId;

  @BeforeEach
  void 会員を登録する() {
    scenes = new ErasureScenes(jdbc);
    taro = testAccounts.customer("例 太郎", "taro@example.com");
    taroId = jdbc.queryForObject("select customer_id from accounts.customer", Long.class);
  }

  @Test
  void 出荷日が今日以降の受注済があれば_何も消さず_注文番号をすべて示す() {
    long today = scenes.webOrder(taroId, "ACCEPTED", TODAY, "おめでとう");
    long later = scenes.webOrder(taroId, "ACCEPTED", TODAY.plusDays(30), null);
    scenes.webOrder(taroId, "ACCEPTED", TODAY.minusDays(1), "おめでとう");
    logIn();
    List<String> orders = scenes.allFields();
    String customer = customerRow();

    Result<ErasedCustomer> result = erasure.eraseCustomer("taro@example.com");

    assertThat(result)
        .isInstanceOfSatisfying(
            Result.Refused.class,
            refused -> {
              assertThat(refused.reason()).isEqualTo(RefusalReason.OPEN_ORDER_EXISTS);
              assertThat(refused.detail()).isEqualTo(today + "," + later);
            });
    assertThat(scenes.allFields()).isEqualTo(orders);
    assertThat(customerRow()).isEqualTo(customer);
    assertThat(countOf("accounts.login_session")).isEqualTo(1);
  }

  @Test
  void 出荷日が今日の受注は含め_取り消した受注と_昨日以前の受注は含めない() {
    long today = scenes.webOrder(taroId, "ACCEPTED", TODAY, "おめでとう");
    scenes.webOrder(taroId, "CANCELLED", TODAY.plusDays(5), "おめでとう");
    scenes.webOrder(taroId, "ACCEPTED", TODAY.minusDays(1), "おめでとう");

    assertThat(openNumbersOf(erasure.eraseCustomer("taro@example.com"))).isEqualTo("" + today);

    testClock.set(TestClock.DEFAULT_NOW.plusDays(1));
    assertThat(erasure.eraseCustomer("taro@example.com")).isInstanceOf(Result.Ok.class);
  }

  @Test
  void 消去すると_会員と全受注の個人情報が置き換わり_金額と商品と日付と状態は残る() {
    long first = scenes.webOrder(taroId, "ACCEPTED", TODAY.minusDays(1), "おめでとう");
    long cancelled = scenes.webOrder(taroId, "CANCELLED", TODAY.plusDays(9), null);
    jdbc.update(
        "update ordering.customer_order set message = null where order_number = ?", cancelled);
    long other = scenes.phoneOrder("ACCEPTED", TODAY.minusDays(2), "おめでとう");
    List<String> keptBefore = scenes.keptFields();
    String otherBefore = row(other);

    Result<ErasedCustomer> result = erasure.eraseCustomer(" Taro@Example.COM ");

    assertThat(result).isEqualTo(Result.ok(new ErasedCustomer(taroId, List.of(first, cancelled))));
    assertThat(customerRow())
        .contains("消去済み", "erased-" + taroId + "@erased.invalid", "erased")
        .doesNotContain("例 太郎", "taro@example.com", "000-0000-0001");
    assertThat(row(first))
        .contains("消去済み")
        .doesNotContain("例 太郎", "例 花子", "東京都", "000-0000-0001", "おめでとう");
    assertThat(
            jdbc.queryForObject(
                "select message from ordering.customer_order where order_number = ?",
                String.class,
                cancelled))
        .as("元からないメッセージは、空のまま")
        .isNull();
    assertThat(scenes.keptFields()).isEqualTo(keptBefore);
    assertThat(row(other)).isEqualTo(otherBefore);
  }

  @Test
  void ログインの状態とログインの失敗の記録が消え_元のパスワードではログインできない() {
    logIn();
    accounts.loginCustomer(
        SessionToken.NONE, new Credentials("taro@example.com", UUID.randomUUID().toString()));
    assertThat(countOf("accounts.login_failure")).isEqualTo(1);

    erasure.eraseCustomer("taro@example.com");

    assertThat(countOf("accounts.login_session")).isZero();
    assertThat(countOf("accounts.login_failure")).isZero();
    assertThat(accounts.loginCustomer(SessionToken.NONE, taro))
        .isEqualTo(Result.refused(RefusalReason.CREDENTIALS_MISMATCH));
  }

  @Test
  void 消した後に同じメールアドレスで呼ぶと見つからず_新しく会員登録できる() {
    assertThat(erasure.eraseCustomer("taro@example.com")).isInstanceOf(Result.Ok.class);

    assertThat(erasure.eraseCustomer("taro@example.com"))
        .isEqualTo(Result.refused(RefusalReason.NOT_FOUND));
    assertThat(erasure.eraseCustomer("nobody@example.com"))
        .isEqualTo(Result.refused(RefusalReason.NOT_FOUND));
    assertThat(
            accounts.registerCustomer(
                SessionToken.NONE, testAccounts.registration("例 太郎", "taro@example.com")))
        .isInstanceOf(Result.Ok.class);
  }

  @Test
  void 途中で失敗したら_受注も会員も何も消えていない状態に戻る() {
    scenes.webOrder(taroId, "ACCEPTED", TODAY.minusDays(1), "おめでとう");
    logIn();
    List<String> orders = scenes.allFields();
    String customer = customerRow();
    jdbc.execute(
        """
        create or replace function public.break_update() returns trigger language plpgsql as
        $$ begin raise exception 'こわしました'; end $$
        """);
    jdbc.execute(
        "create trigger break_update before update on accounts.customer"
            + " for each row execute function public.break_update()");
    try {
      assertThatThrownBy(() -> erasure.eraseCustomer("taro@example.com"))
          .isInstanceOf(RuntimeException.class);
    } finally {
      jdbc.execute("drop trigger break_update on accounts.customer");
      jdbc.execute("drop function public.break_update()");
    }

    assertThat(scenes.allFields()).isEqualTo(orders);
    assertThat(customerRow()).isEqualTo(customer);
    assertThat(countOf("accounts.login_session")).isEqualTo(1);
  }

  @Test
  void 消去と同時に受け付けた受注も_消去の対象に入る() throws Exception {
    Result<ErasedCustomer> result;
    // 受け付けの保存の中と同じに、会員の行を共有ロックして受注を足し、消去が待っていることを確かめてから保存する
    try (var held =
            new HeldChange(
                jdbc,
                "select customer_id from accounts.customer where customer_id = "
                    + taroId
                    + " for share",
                """
                insert into ordering.customer_order (
                  order_number, channel, status, received_at, submission_key, customer_id,
                  orderer_name, orderer_phone, bouquet_id, bouquet_name, price, delivery_date,
                  shipping_date, recipient_name, recipient_address, recipient_phone, message)
                values (nextval('ordering.order_number_seq'), 'WEB', 'ACCEPTED',
                  '2026-12-01T10:00:00+09:00', 'late-key', %d, '例 太郎', '000-0000-0001', 1,
                  '記念日のバラ', 5000, '2026-12-10', '2026-12-09', '例 花子', '東京都例区例町 1-2-3',
                  '000-0000-0002', 'おめでとう')
                """
                    .formatted(taroId));
        var executor = Executors.newSingleThreadExecutor()) {
      Future<Result<ErasedCustomer>> running =
          executor.submit(() -> erasure.eraseCustomer("taro@example.com"));
      held.awaitWaiting(1);
      held.commit();
      result = running.get();
    }

    assertThat(result).isInstanceOf(Result.Ok.class);
    assertThat(((Result.Ok<ErasedCustomer>) result).value().orderNumbers()).hasSize(1);
    assertThat(
            jdbc.queryForObject(
                "select recipient_name || orderer_name from ordering.customer_order", String.class))
        .isEqualTo("消去済み消去済み");
  }

  @Test
  void 消去の命令の数は_受注の件数で増えない() {
    scenes.pastOrders(taroId, 3);
    int few = queryCounter.countDuring(() -> erasure.eraseCustomer("taro@example.com"));

    Credentials jiro = testAccounts.customer("例 次郎", "jiro@example.com");
    long jiroId =
        jdbc.queryForObject(
            "select customer_id from accounts.customer where email = ?", Long.class, jiro.email());
    scenes.pastOrders(jiroId, 300);
    int many = queryCounter.countDuring(() -> erasure.eraseCustomer("jiro@example.com"));

    assertThat(many).isEqualTo(few);
  }

  private void logIn() {
    accounts.loginCustomer(SessionToken.NONE, taro);
  }

  private String customerRow() {
    return jdbc.queryForObject(
        "select t::text from accounts.customer t where customer_id = ?", String.class, taroId);
  }

  private String row(long orderNumber) {
    return jdbc.queryForObject(
        "select t::text from ordering.customer_order t where order_number = ?",
        String.class,
        orderNumber);
  }

  /** 結果が OPEN_ORDER_EXISTS のとき、その注文番号の文字を返します。 */
  private static String openNumbersOf(Result<ErasedCustomer> result) {
    return ((Result.Refused<ErasedCustomer>) result).detail();
  }
}
