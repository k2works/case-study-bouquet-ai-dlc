package com.bouquet.accounts;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.parts.Operator;
import com.bouquet.accounts.parts.OperatorCheck;
import com.bouquet.accounts.parts.Requirement;
import com.bouquet.accounts.screen.AccountsScreen;
import com.bouquet.accounts.screen.Credentials;
import com.bouquet.accounts.screen.LoginTicket;
import com.bouquet.accounts.screen.SessionExpiry;
import com.bouquet.accounts.screen.SessionScreen;
import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.catalog.screen.ItemRegistration;
import com.bouquet.ordering.screen.OrderListFilter;
import com.bouquet.ordering.screen.OrderingScreen;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestClock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.function.BiFunction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** ログインの期限とログアウトの決まりを確かめます（BR10.1、BR10.2、BR11.1、BR11.2、NFR1.8、NFR4.12〜NFR4.14）。 */
@Tag("u2")
@ExtendWith(OutputCaptureExtension.class)
class SessionExpiryTest extends DatabaseTest {

  private static final OffsetDateTime START = TestClock.DEFAULT_NOW;
  private static final Duration LIFETIME = Duration.ofHours(2);

  /** ログインを使う入口です。 */
  private enum Entry {
    BUSINESS((test, token) -> test.catalog.items(token)),
    READ((test, token) -> test.sessions.readExpiry(token)),
    EXTEND((test, token) -> test.sessions.extend(token)),
    OPENED((test, token) -> test.sessions.screenOpened(token)),
    CURRENT((test, token) -> test.accounts.currentOperator(token));

    private final BiFunction<SessionExpiryTest, SessionToken, Result<?>> call;

    Entry(BiFunction<SessionExpiryTest, SessionToken, Result<?>> call) {
      this.call = call;
    }
  }

  @Autowired private AccountsScreen accounts;
  @Autowired private SessionScreen sessions;
  @Autowired private CatalogScreen catalog;
  @Autowired private OrderingScreen ordering;
  @Autowired private OperatorCheck operatorCheck;
  @Autowired private TestAccounts testAccounts;

  private SessionToken token;

  @BeforeEach
  void フローリストでログインする() {
    token = testAccounts.loggedInStaff(Role.FLORIST);
  }

  @ParameterizedTest
  @EnumSource(Entry.class)
  void 最後の操作から_2_時間ちょうどで切れ_その_1_秒前までは使える(Entry entry) {
    testClock.set(START.plus(LIFETIME).minusSeconds(1));
    assertThat(entry.call.apply(this, token)).isInstanceOf(Result.Ok.class);

    testClock.set(lastActivity().plus(LIFETIME));
    OffsetDateTime before = lastActivity();

    assertThat(entry.call.apply(this, token))
        .isEqualTo(Result.refused(RefusalReason.SESSION_EXPIRED));
    assertThat(lastActivity()).as("切れたログインは延びない").isEqualTo(before);
  }

  @ParameterizedTest
  @EnumSource(Entry.class)
  void 停止されたスタッフのログインは_すぐに使えなくなり_延びない(Entry entry, CapturedOutput output) {
    jdbc.update("update accounts.staff_member set active = false");
    testClock.set(START.plusMinutes(10));

    assertThat(entry.call.apply(this, token))
        .isEqualTo(Result.refused(RefusalReason.NOT_LOGGED_IN));

    assertThat(lastActivity()).isEqualTo(START);
    assertThat(output).containsOnlyOnce("type=STAFF_INACTIVE");
  }

  @Test
  void 期限を読むだけでは延びず_残りの秒の数が分かる() {
    testClock.set(START.plusMinutes(30));

    assertThat(sessions.readExpiry(token))
        .isEqualTo(
            Result.ok(
                new SessionExpiry(
                    START.plusMinutes(120), START.plusMinutes(115), 85 * 60, 90 * 60)));
    assertThat(accounts.currentOperator(token)).isInstanceOf(Result.Ok.class);

    assertThat(lastActivity()).isEqualTo(START);
  }

  @Test
  void 知らせる時刻を過ぎたら_知らせるまでの残りは_0_になり_1_秒に満たない残りは切り上げる() {
    testClock.set(START.plusMinutes(117).plusNanos(500_000_000));

    SessionExpiry expiry = valueOf(sessions.readExpiry(token));

    assertThat(expiry.secondsUntilWarning()).isZero();
    assertThat(expiry.secondsUntilExpiry()).isEqualTo(180);
  }

  @Test
  void 延長と画面を開いたことで_その時刻から_2_時間に延びる() {
    testClock.set(START.plusMinutes(116));
    assertThat(valueOf(sessions.extend(token)).secondsUntilExpiry()).isEqualTo(7_200);
    assertThat(lastActivity()).isEqualTo(START.plusMinutes(116));

    testClock.set(START.plusMinutes(120));
    assertThat(valueOf(sessions.screenOpened(token)).secondsUntilWarning()).isEqualTo(6_900);
    assertThat(lastActivity()).isEqualTo(START.plusMinutes(120));
  }

  @Test
  void 業務の操作を断ったときも_ログインの期限は延びる() {
    testClock.set(START.plusMinutes(30));

    assertThat(ordering.orders(token, OrderListFilter.none()))
        .isEqualTo(Result.refused(RefusalReason.ROLE_MISSING));
    assertThat(lastActivity()).isEqualTo(START.plusMinutes(30));

    testClock.set(START.plusMinutes(40));
    assertThat(catalog.registerItem(token, new ItemRegistration("", "", "", "", "")))
        .isInstanceOf(Result.Refused.class);
    assertThat(lastActivity()).isEqualTo(START.plusMinutes(40));

    testClock.set(START.plusMinutes(50));
    assertThat(operatorCheck.check(token, Requirement.customer()))
        .isEqualTo(Result.refused(RefusalReason.CUSTOMER_ONLY));
    assertThat(lastActivity()).isEqualTo(START.plusMinutes(50));
  }

  @Test
  void 役割を変えると_次の操作から変わる() {
    jdbc.update("update accounts.staff_role set role = 'ORDER_CLERK'");

    Result<Operator> result = operatorCheck.check(token, Requirement.staff(Role.ORDER_CLERK));

    assertThat(valueOf(result).roles()).containsExactly(Role.ORDER_CLERK);
    assertThat(operatorCheck.check(token, Requirement.staff(Role.FLORIST)))
        .isEqualTo(Result.refused(RefusalReason.ROLE_MISSING));
  }

  @Test
  void 期限の更新は_1_回の操作で_1_回までで_1_秒以内の続けた操作では書かない() {
    testClock.set(START.plusMinutes(1));

    assertThat(queryCounter.writesDuring(() -> catalog.items(token))).hasSize(1);
    assertThat(queryCounter.writesDuring(() -> catalog.items(token))).isEmpty();
    assertThat(queryCounter.writesDuring(() -> sessions.readExpiry(token))).isEmpty();
  }

  @Test
  void ログアウトすると_そのログインだけが消え_ほかの機器のログインは残る() {
    Credentials taro = testAccounts.customer("例 太郎", "taro@example.com");
    SessionToken here = tokenOf(accounts.loginCustomer(SessionToken.NONE, taro));
    SessionToken other = tokenOf(accounts.loginCustomer(SessionToken.NONE, taro));

    assertThat(accounts.logout(here)).isEqualTo(Result.ok(null));

    assertThat(accounts.currentOperator(here))
        .isEqualTo(Result.refused(RefusalReason.NOT_LOGGED_IN));
    assertThat(accounts.currentOperator(other)).isInstanceOf(Result.Ok.class);
  }

  @Test
  void ログインがないときも_消えているときも_切れているときも_ログアウトは同じ結果になる() {
    assertThat(accounts.logout(SessionToken.NONE)).isEqualTo(Result.ok(null));
    assertThat(accounts.logout(new SessionToken("でたらめな番号"))).isEqualTo(Result.ok(null));

    testClock.set(START.plusHours(3));
    assertThat(accounts.logout(token)).isEqualTo(Result.ok(null));
    assertThat(accounts.logout(token)).isEqualTo(Result.ok(null));

    assertThat(countOf("accounts.login_session")).isZero();
  }

  @ParameterizedTest
  @EnumSource(Entry.class)
  void ログインの状態がなければ_切れたときとは別の理由で断る(Entry entry) {
    assertThat(entry.call.apply(this, SessionToken.NONE))
        .isEqualTo(Result.refused(RefusalReason.NOT_LOGGED_IN));
  }

  private OffsetDateTime lastActivity() {
    return jdbc.queryForObject(
            "select last_activity_at from accounts.login_session", OffsetDateTime.class)
        .withOffsetSameInstant(START.getOffset());
  }

  private static SessionToken tokenOf(Result<LoginTicket> result) {
    return valueOf(result).token();
  }

  private static <T> T valueOf(Result<T> result) {
    assertThat(result).isInstanceOf(Result.Ok.class);
    return ((Result.Ok<T>) result).value();
  }
}
