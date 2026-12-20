package com.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.screen.AccountsScreen;
import com.bouquet.accounts.screen.Credentials;
import com.bouquet.catalog.screen.BouquetRegistration;
import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.catalog.screen.ItemRegistration;
import com.bouquet.ordering.screen.OrderNumber;
import com.bouquet.ordering.screen.OrderingScreen;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.BrokenInsert;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestClock;
import com.bouquet.testing.TestShop;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 断る理由ごとに、前と後のすべての表の中身を比べ、残してよいものだけが変わることを確かめます（BR9.6、BR10.2、NFR8.7）。 */
@Tag("u2")
class RefusalRecordsTest extends DatabaseTest {

  private static final String SESSION = "accounts.login_session";
  private static final String FAILURE = "accounts.login_failure";

  @Autowired private AccountsScreen accounts;
  @Autowired private CatalogScreen catalog;
  @Autowired private OrderingScreen ordering;
  @Autowired private TestAccounts testAccounts;
  @Autowired private TestShop shop;

  private SessionToken customer;
  private SessionToken florist;

  @BeforeEach
  void 表に中身を入れて_10_分進める() {
    shop.bouquet("記念日のバラ", 5000);
    shop.orders(2);
    customer = testAccounts.loggedInCustomer();
    florist = testAccounts.loggedInStaff(Role.FLORIST);
    testClock.set(TestClock.DEFAULT_NOW.plusMinutes(10));
  }

  @Test
  void ログインがない人と切れた人を断ると_何も変わらない() {
    assertChanges(
        RefusalReason.NOT_LOGGED_IN, () -> catalog.registerItem(SessionToken.NONE, item()));

    testClock.set(TestClock.DEFAULT_NOW.plusHours(2));
    assertChanges(RefusalReason.SESSION_EXPIRED, () -> catalog.registerItem(florist, item()));
    assertChanges(RefusalReason.SESSION_EXPIRED, () -> ordering.issueSubmissionKey(customer));
  }

  @Test
  void 種類か役割が違うか_対象がないか_入力の誤りで断ると_最後の操作の日時だけが変わる() {
    assertChanges(RefusalReason.STAFF_ONLY, () -> catalog.registerItem(customer, item()), SESSION);
    assertChanges(RefusalReason.CUSTOMER_ONLY, () -> ordering.issueSubmissionKey(florist), SESSION);
    testClock.set(TestClock.DEFAULT_NOW.plusMinutes(20));
    assertChanges(RefusalReason.ROLE_MISSING, () -> catalog.registerItem(florist, item()), SESSION);
    assertChanges(
        RefusalReason.NOT_FOUND, () -> ordering.ownOrder(customer, new OrderNumber(999)), SESSION);
    testClock.set(TestClock.DEFAULT_NOW.plusMinutes(30));
    assertChanges(
        RefusalReason.INVALID_INPUT,
        () -> catalog.registerBouquet(florist, new BouquetRegistration("", "", "", List.of())),
        SESSION);
  }

  @Test
  void ログインの失敗では_失敗の記録だけが変わり_停止中は何も変わらない() {
    Supplier<Result<?>> failing =
        () ->
            accounts.loginCustomer(
                customer, new Credentials("taro@example.com", "chigau-aikotoba"));
    for (int i = 1; i <= 4; i++) {
      assertChanges(RefusalReason.CREDENTIALS_MISMATCH, failing, FAILURE);
    }
    assertChanges(RefusalReason.LOGIN_STOPPED, failing, FAILURE);
    assertChanges(RefusalReason.LOGIN_STOPPED, failing);
    assertChanges(
        RefusalReason.INVALID_INPUT,
        () -> accounts.loginCustomer(customer, new Credentials("", "")));
  }

  @Test
  void 故障では_最後の操作の日時も変わらない() {
    Map<String, String> before = contents();

    try (var _ = new BrokenInsert(jdbc, "catalog.bouquet_component", "true")) {
      assertThat(
              catalog.registerBouquet(
                  florist,
                  new BouquetRegistration(
                      "季節のブーケ",
                      "3500",
                      "ON_SALE",
                      List.of(new BouquetRegistration.Line("1", "3")))))
          .isEqualTo(Result.failed());
    }

    assertThat(contents()).isEqualTo(before);
  }

  private static ItemRegistration item() {
    return new ItemRegistration("赤バラ", "5", "10", "2", "A 生花");
  }

  private void assertChanges(
      RefusalReason reason, Supplier<Result<?>> operation, String... changedTables) {
    Map<String, String> before = contents();

    assertThat(operation.get().refusedFor(reason)).as(reason.name()).isTrue();

    Map<String, String> after = contents();
    TreeSet<String> changed = new TreeSet<>(after.keySet());
    changed.removeIf(table -> after.get(table).equals(before.get(table)));
    assertThat(changed).as(reason.name()).containsExactly(changedTables);
  }

  /** すべての表の、すべての行の中身です。 */
  private Map<String, String> contents() {
    Map<String, String> contents = new TreeMap<>();
    jdbc.queryForList(
            """
            select table_schema || '.' || table_name from information_schema.tables
            where table_schema in ('accounts', 'catalog', 'ordering')
            """,
            String.class)
        .forEach(table ->
            contents.put(
                table,
                jdbc.queryForObject(
                    "select coalesce(string_agg(t::text, '|' order by t::text), '') from "
                        + table
                        + " t",
                    String.class)));
    return contents;
  }
}
