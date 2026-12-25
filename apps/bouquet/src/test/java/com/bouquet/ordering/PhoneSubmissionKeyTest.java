package com.bouquet.ordering;

import static com.bouquet.ordering.PhoneScenes.entry;
import static com.bouquet.ordering.PhoneScenes.order;
import static com.bouquet.ordering.PhoneScenes.value;
import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.ordering.screen.OrderingScreen;
import com.bouquet.ordering.screen.OwnOrder;
import com.bouquet.ordering.screen.PlacedOrder;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestShop;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 確定用の番号の取り違えを、組み合わせごとに確かめます（NFR5.45、BR38.5）。 */
@Tag("u8")
class PhoneSubmissionKeyTest extends DatabaseTest {

  private static final Result<PlacedOrder> NOT_ISSUED =
      Result.invalid(List.of(new FieldError("submissionKey", FieldReason.FORMAT)));

  @Autowired private OrderingScreen ordering;
  @Autowired private TestAccounts accounts;
  @Autowired private TestShop shop;

  private SessionToken clerkA;
  private SessionToken clerkB;
  private SessionToken taro;
  private long bouquetId;

  @BeforeEach
  void 受注スタッフ_2_人と得意先がログインし_花束を用意する() {
    clerkA = accounts.loggedInStaff(Role.ORDER_CLERK);
    clerkB = accounts.loggedInStaff(Role.ORDER_CLERK);
    taro = accounts.loggedInCustomer("例 太郎", "taro@example.com");
    bouquetId = shop.bouquet("春の花束", 5000);
  }

  private String phoneKey(SessionToken token) {
    return value(ordering.issuePhoneSubmissionKey(token)).value();
  }

  private String webKey(SessionToken token) {
    return value(ordering.issueSubmissionKey(token)).value();
  }

  private Result<PlacedOrder> phone(SessionToken token, String key) {
    return ordering.placePhoneOrder(token, key, entry(bouquetId, "2026-12-25"));
  }

  @Test
  void 発行した受注スタッフ本人が使えば_通る() {
    assertThat(phone(clerkA, phoneKey(clerkA))).isInstanceOf(Result.Ok.class);
  }

  @Test
  void 別の受注スタッフが使うと_受注がまだなければ_発行していない番号と同じに断る() {
    assertThat(phone(clerkB, phoneKey(clerkA))).isEqualTo(NOT_ISSUED);
    assertThat(countOf("ordering.customer_order")).isZero();
  }

  @Test
  void 電話の受注がすでにあれば_別の受注スタッフにも最初の注文番号を返す() {
    String key = phoneKey(clerkA);
    PlacedOrder first = value(phone(clerkA, key));

    assertThat(phone(clerkB, key))
        .isEqualTo(Result.ok(new PlacedOrder(first.orderNumber(), false)));
    assertThat(countOf("ordering.customer_order")).isEqualTo(1);
  }

  @Test
  void 電話の受注の番号を_得意先が_WEB_の確定で使うと_発行していない番号と同じに断る() {
    String key = phoneKey(clerkA);
    value(phone(clerkA, key));

    assertThat(ordering.placeWebOrder(taro, key, order(bouquetId, "2026-12-25")))
        .isEqualTo(NOT_ISSUED);
    assertThat(countOf("ordering.customer_order")).isEqualTo(1);
  }

  @Test
  void WEB_の受注の番号を_受注スタッフが電話注文で使うと_同じに断る() {
    String key = webKey(taro);
    value(ordering.placeWebOrder(taro, key, order(bouquetId, "2026-12-25")));

    assertThat(phone(clerkA, key)).isEqualTo(NOT_ISSUED);
    assertThat(countOf("ordering.customer_order")).isEqualTo(1);
  }

  @Test
  void 得意先が発行した番号を_受注スタッフが使うと_受注がまだなければ断る() {
    assertThat(phone(clerkA, webKey(taro))).isEqualTo(NOT_ISSUED);
    assertThat(countOf("ordering.customer_order")).isZero();
  }

  @Test
  void スタッフが発行した番号を_得意先が_WEB_の確定で使うと_受注がまだなければ断る() {
    assertThat(ordering.placeWebOrder(taro, phoneKey(clerkA), order(bouquetId, "2026-12-25")))
        .isEqualTo(NOT_ISSUED);
    assertThat(countOf("ordering.customer_order")).isZero();
  }

  @Test
  void 自分の注文を読む振る舞いは_電話の受注を得意先に見せないまま変わらない() {
    PlacedOrder phoneOrder = value(phone(clerkA, phoneKey(clerkA)));
    PlacedOrder webOrder =
        value(ordering.placeWebOrder(taro, webKey(taro), order(bouquetId, "2026-12-25")));

    assertThat(ordering.ownOrder(taro, phoneOrder.orderNumber()))
        .isEqualTo(Result.refused(RefusalReason.NOT_FOUND));
    assertThat(ordering.ownOrder(taro, webOrder.orderNumber())).isInstanceOf(Result.Ok.class);
    assertThat(value(ordering.ownOrder(taro, webOrder.orderNumber()))).isInstanceOf(OwnOrder.class);
  }
}
