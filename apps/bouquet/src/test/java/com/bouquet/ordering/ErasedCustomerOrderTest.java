package com.bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.ordering.screen.OrderEntry;
import com.bouquet.ordering.screen.OrderingScreen;
import com.bouquet.ordering.screen.PlacedOrder;
import com.bouquet.ordering.screen.SubmissionKey;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HeldChange;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestShop;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 消した会員の連絡先では、受注を受け付けないことを確かめます（NFR7.5）。会員を消す操作と同じ形の置き換えを、表に直接書いて作ります。 */
@Tag("u7")
class ErasedCustomerOrderTest extends DatabaseTest {

  private static final String ERASE_CUSTOMER =
      """
      update accounts.customer set name = '消去済み', email = 'erased-1@erased.invalid',
        phone = '消去済み', password_hash = 'erased'
      """;

  @Autowired private OrderingScreen ordering;
  @Autowired private TestAccounts accounts;
  @Autowired private TestShop shop;

  private SessionToken taro;
  private long bouquetId;

  @BeforeEach
  void 得意先がログインし_花束を用意する() {
    taro = accounts.loggedInCustomer("例 太郎", "taro@example.com");
    bouquetId = shop.bouquet("春の花束", 5000);
  }

  @Test
  void 消去済みの会員の連絡先では_受注を受け付けず_受注を作らない() {
    String key = newKey();
    jdbc.update(ERASE_CUSTOMER);

    assertThat(place(key)).isEqualTo(Result.refused(RefusalReason.NOT_FOUND));

    assertThat(countOf("ordering.customer_order")).isZero();
  }

  @Test
  void 消去が先に保存されると_待っていた受け付けは_消去済みの会員として断る() throws Exception {
    String key = newKey();

    Result<PlacedOrder> result;
    try (var held = new HeldChange(jdbc, ERASE_CUSTOMER);
        var executor = Executors.newSingleThreadExecutor()) {
      Future<Result<PlacedOrder>> running = executor.submit(() -> place(key));
      held.awaitWaiting(1);
      held.commit();
      result = running.get();
    }

    assertThat(result).isEqualTo(Result.refused(RefusalReason.NOT_FOUND));
    assertThat(countOf("ordering.customer_order")).isZero();
  }

  @Test
  void 消去されていない会員は_これまでどおり受け付ける() {
    assertThat(place(newKey())).isInstanceOf(Result.Ok.class);

    assertThat(countOf("ordering.customer_order")).isEqualTo(1);
    assertThat(
            jdbc.queryForObject("select orderer_name from ordering.customer_order", String.class))
        .isEqualTo("例 太郎");
  }

  private String newKey() {
    return ((Result.Ok<SubmissionKey>) ordering.issueSubmissionKey(taro)).value().value();
  }

  private Result<PlacedOrder> place(String key) {
    return ordering.placeWebOrder(
        taro,
        key,
        new OrderEntry(
            String.valueOf(bouquetId),
            "2026-12-25",
            "例 花子",
            "東京都例区例町 1-2-3",
            "000-0000-0002",
            "おめでとう"));
  }
}
