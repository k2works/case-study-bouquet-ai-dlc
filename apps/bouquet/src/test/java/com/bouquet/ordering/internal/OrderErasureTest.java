package com.bouquet.ordering.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.ordering.parts.ErasureTarget;
import com.bouquet.ordering.parts.PersonalDataErasure;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.ErasureScenes;
import com.bouquet.testing.TestAccounts;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 受注 1 件の個人情報の消去と、消えたかの確かめを確かめます（BR33.3、BR35.1）。例用の値だけを使います。 */
@Tag("u7")
class OrderErasureTest extends DatabaseTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 21);
  private static final LocalDate PAST = TODAY.minusDays(1);

  @Autowired private PersonalDataErasure erasure;
  @Autowired private TestAccounts testAccounts;

  private ErasureScenes scenes;
  private long customerId;

  @BeforeEach
  void 会員を登録する() {
    scenes = new ErasureScenes(jdbc);
    testAccounts.customer("例 太郎", "taro@example.com");
    customerId = jdbc.queryForObject("select customer_id from accounts.customer", Long.class);
  }

  @Test
  void 電話の受注は_届け先だけ_注文者だけ_両方を選んで消せる() {
    long number = scenes.phoneOrder("ACCEPTED", PAST, "おめでとう");

    assertThat(erasure.eraseOrder(number, ErasureTarget.RECIPIENT)).isEqualTo(Result.ok(number));
    assertThat(row(number))
        .contains("消去済み")
        .doesNotContain("例 花子", "東京都", "おめでとう")
        .contains("例 太郎");

    assertThat(erasure.eraseOrder(number, ErasureTarget.ORDERER)).isEqualTo(Result.ok(number));
    assertThat(row(number)).doesNotContain("例 太郎", "000-0000-0001");
  }

  @Test
  void 両方を選ぶと_注文者と届け先がともに消え_金額と商品と日付と状態は残る() {
    long number = scenes.phoneOrder("ACCEPTED", PAST, null);
    List<String> kept = scenes.keptFields();

    erasure.eraseOrder(number, ErasureTarget.BOTH);

    assertThat(row(number)).doesNotContain("例 太郎", "例 花子", "東京都", "000-0000-0001");
    assertThat(scenes.keptFields()).isEqualTo(kept);
    assertThat(jdbc.queryForObject("select message from ordering.customer_order", String.class))
        .as("元からないメッセージは、空のまま")
        .isNull();
  }

  @Test
  void 同じ消去をくり返しても成功し_ほかの受注は変わらない() {
    long number = scenes.phoneOrder("ACCEPTED", PAST, "おめでとう");
    long other = scenes.phoneOrder("ACCEPTED", PAST, "おめでとう");
    String otherBefore = row(other);

    erasure.eraseOrder(number, ErasureTarget.BOTH);
    assertThat(erasure.eraseOrder(number, ErasureTarget.BOTH)).isEqualTo(Result.ok(number));

    assertThat(row(other)).isEqualTo(otherBefore);
  }

  @Test
  void 会員の注文の注文者は消せず_届け先だけなら消せる() {
    long number = scenes.webOrder(customerId, "ACCEPTED", PAST, "おめでとう");
    String before = row(number);

    assertThat(erasure.eraseOrder(number, ErasureTarget.ORDERER))
        .isEqualTo(Result.invalid(List.of(new FieldError("target", FieldReason.FORMAT))));
    assertThat(erasure.eraseOrder(number, ErasureTarget.BOTH))
        .isEqualTo(Result.invalid(List.of(new FieldError("target", FieldReason.FORMAT))));
    assertThat(row(number)).isEqualTo(before);

    assertThat(erasure.eraseOrder(number, ErasureTarget.RECIPIENT)).isEqualTo(Result.ok(number));
    assertThat(row(number)).doesNotContain("例 花子", "東京都").contains("例 太郎");
  }

  @Test
  void 出荷日が今日以降の受注済は_何も消さず断る_取り消した受注は消せる() {
    long open = scenes.phoneOrder("ACCEPTED", TODAY, "おめでとう");
    long cancelled = scenes.phoneOrder("CANCELLED", TODAY.plusDays(3), "おめでとう");
    String before = row(open);

    Result<Long> refused = erasure.eraseOrder(open, ErasureTarget.BOTH);

    assertThat(refused)
        .isEqualTo(new Result.Refused<Long>(RefusalReason.OPEN_ORDER_EXISTS, List.of(), "" + open));
    assertThat(row(open)).isEqualTo(before);
    assertThat(erasure.eraseOrder(cancelled, ErasureTarget.BOTH)).isEqualTo(Result.ok(cancelled));
  }

  @Test
  void 注文番号がなければ見つからないとして断る() {
    assertThat(erasure.eraseOrder(999_999L, ErasureTarget.BOTH))
        .isEqualTo(Result.refused(RefusalReason.NOT_FOUND));
  }

  @Test
  void 消えたかの確かめは_残っている場所の名前だけを返し_値は返さない() {
    long number = scenes.phoneOrder("ACCEPTED", PAST, "おめでとう");
    erasure.eraseOrder(number, ErasureTarget.RECIPIENT);

    Result<List<String>> result = erasure.remaining(List.of(number), null, ErasureTarget.BOTH);

    List<String> places = ((Result.Ok<List<String>>) result).value();
    assertThat(places).containsExactly("受注 " + number + " の注文者の氏名", "受注 " + number + " の注文者の電話番号");
    assertThat(String.join("", places)).doesNotContain("例 太郎", "000-0000-0001");
  }

  @Test
  void 届け先だけを確かめる指定なら_注文者は見ない_すべて消えていれば空を返す() {
    long number = scenes.phoneOrder("ACCEPTED", PAST, "おめでとう");
    erasure.eraseOrder(number, ErasureTarget.RECIPIENT);

    assertThat(erasure.remaining(List.of(number), null, ErasureTarget.RECIPIENT))
        .isEqualTo(Result.ok(List.of()));
  }

  @Test
  void 消していない届け先は_項目ごとに場所の名前で返す() {
    long number = scenes.phoneOrder("ACCEPTED", PAST, "おめでとう");

    List<String> places =
        ((Result.Ok<List<String>>)
                erasure.remaining(List.of(number), null, ErasureTarget.RECIPIENT))
            .value();

    assertThat(places)
        .containsExactly(
            "受注 " + number + " の届け先の氏名",
            "受注 " + number + " の届け先の住所",
            "受注 " + number + " の届け先の電話番号",
            "受注 " + number + " のメッセージ");
  }

  @Test
  void 注文番号がなければ_その旨を返し_会員の確かめは会員と受注の両方を見る() {
    long number = scenes.webOrder(customerId, "ACCEPTED", PAST, null);

    List<String> places =
        ((Result.Ok<List<String>>) erasure.remaining(List.of(number, 999_999L), customerId, null))
            .value();

    assertThat(places)
        .contains(
            "受注 999999 がない",
            "会員 " + customerId + " の氏名",
            "会員 " + customerId + " のメールアドレス",
            "会員 " + customerId + " の電話番号",
            "受注 " + number + " の注文者の氏名");
    assertThat(String.join("", places)).doesNotContain("taro@example.com", "例 太郎");
  }

  @Test
  void ログインの状態が残った会員は_消えていないとして返す() {
    long number = scenes.webOrder(customerId, "ACCEPTED", PAST, null);
    erasure.eraseCustomer("taro@example.com");
    assertThat(erasure.remaining(List.of(number), customerId, null))
        .isEqualTo(Result.ok(List.of()));
    jdbc.update(
        "insert into accounts.login_session (session_id, account_kind, account_id, last_activity_at)"
            + " values (md5('a') || md5('b'), 'CUSTOMER', ?, now())",
        customerId);

    List<String> places =
        ((Result.Ok<List<String>>) erasure.remaining(List.of(number), customerId, null)).value();

    assertThat(places).containsExactly("会員 " + customerId + " のログインの状態");
  }

  @Test
  void 会員の側と受注の側の_消去済みの値は同じ() {
    long number = scenes.webOrder(customerId, "ACCEPTED", PAST, "おめでとう");
    erasure.eraseCustomer("taro@example.com");

    // 片方だけ変わると、消した直後の確かめが「残っている」と誤って返す
    assertThat(jdbc.queryForObject("select name from accounts.customer", String.class))
        .isEqualTo(
            jdbc.queryForObject(
                "select recipient_name from ordering.customer_order where order_number = ?",
                String.class,
                number));
    assertThat(erasure.remaining(List.of(number), customerId, null))
        .isEqualTo(Result.ok(List.of()));
  }

  @Test
  void 対象が何もなければ_形の誤りとして断る() {
    assertThat(erasure.remaining(List.of(), null, ErasureTarget.BOTH))
        .isEqualTo(Result.invalid(List.of(new FieldError("target", FieldReason.EMPTY))));
    assertThat(erasure.remaining(List.of(1L), null, null))
        .isEqualTo(Result.invalid(List.of(new FieldError("target", FieldReason.EMPTY))));
  }

  @Test
  void 受注の件数が増えても_確かめの命令の数は増えない() {
    scenes.pastOrders(customerId, 3);
    List<Long> few = numbers();
    int fewCount = queryCounter.countDuring(() -> erasure.remaining(few, null, ErasureTarget.BOTH));

    scenes.pastOrders(customerId, 300);
    List<Long> many = numbers();
    int manyCount =
        queryCounter.countDuring(() -> erasure.remaining(many, null, ErasureTarget.BOTH));

    assertThat(manyCount).isEqualTo(fewCount);
  }

  private List<Long> numbers() {
    return jdbc.queryForList(
        "select order_number from ordering.customer_order order by order_number", Long.class);
  }

  private String row(long number) {
    return jdbc.queryForObject(
        "select t::text from ordering.customer_order t where order_number = ?",
        String.class,
        number);
  }
}
