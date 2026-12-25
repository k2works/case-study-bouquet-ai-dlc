package com.bouquet.ordering;

import static com.bouquet.ordering.PhoneScenes.entry;
import static com.bouquet.ordering.PhoneScenes.order;
import static com.bouquet.ordering.PhoneScenes.value;
import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.ordering.parts.ErasureTarget;
import com.bouquet.ordering.parts.OrderingParts;
import com.bouquet.ordering.parts.OutboundDay;
import com.bouquet.ordering.parts.PersonalDataErasure;
import com.bouquet.ordering.screen.OrderListFilter;
import com.bouquet.ordering.screen.OrderListPage;
import com.bouquet.ordering.screen.OrderListRow;
import com.bouquet.ordering.screen.OrderingScreen;
import com.bouquet.ordering.screen.PlacedOrder;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestShop;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 登録した電話の受注が、一覧、出庫予定、個人情報の消去で WEB の受注と同じに扱われることを確かめます（BR38.7、BR38.8）。 */
@Tag("u8")
class PhoneOrderEffectsTest extends DatabaseTest {

  @Autowired private OrderingScreen ordering;
  @Autowired private OrderingParts parts;
  @Autowired private PersonalDataErasure erasure;
  @Autowired private TestAccounts accounts;
  @Autowired private TestShop shop;

  private SessionToken clerk;
  private SessionToken taro;
  private long bouquetId;

  @BeforeEach
  void ログインし_花束を用意する() {
    clerk = accounts.loggedInStaff(Role.ORDER_CLERK);
    taro = accounts.loggedInCustomer("例 太郎", "taro@example.com");
    bouquetId = shop.bouquet("春の花束", 5000);
  }

  private PlacedOrder placePhone(String date) {
    return value(
        ordering.placePhoneOrder(
            clerk, value(ordering.issuePhoneSubmissionKey(clerk)).value(), entry(bouquetId, date)));
  }

  @Test
  void 受注の一覧に_電話の行として出る() {
    PlacedOrder phone = placePhone("2026-12-25");
    value(
        ordering.placeWebOrder(
            taro,
            value(ordering.issueSubmissionKey(taro)).value(),
            order(bouquetId, "2026-12-26")));

    OrderListPage page = value(ordering.orders(clerk, OrderListFilter.none()));

    assertThat(page.rows()).extracting(OrderListRow::channel).containsExactly("電話", "WEB");
    assertThat(page.rows().getFirst().orderNumber()).isEqualTo(phone.orderNumber());
    assertThat(page.rows().getFirst().ordererName()).isEqualTo("例 電話子");
  }

  @Test
  void 出庫予定に_WEB_の注文と同じに入り_取り消すと外れる() {
    PlacedOrder phone = placePhone("2026-12-25");
    value(
        ordering.placeWebOrder(
            taro,
            value(ordering.issueSubmissionKey(taro)).value(),
            order(bouquetId, "2026-12-25")));
    long itemId = jdbc.queryForObject("select item_id from catalog.item", Long.class);
    LocalDate day = LocalDate.of(2026, 12, 24);

    assertThat(parts.outbound(itemId, day, day)).containsExactly(new OutboundDay(day, 20));

    value(ordering.cancelOrder(clerk, phone.orderNumber()));
    assertThat(parts.outbound(itemId, day, day)).containsExactly(new OutboundDay(day, 10));
  }

  @Test
  void 個人情報の消去と確かめが_U8_の入口で作った受注に動き_注文した人と届け先が残らない() {
    PlacedOrder phone = placePhone("2026-12-25");
    OffsetDateTime afterShipping = OffsetDateTime.parse("2026-12-26T10:00:00+09:00");
    testClock.set(afterShipping);

    assertThat(erasure.eraseOrder(phone.orderNumber().value(), ErasureTarget.BOTH))
        .isEqualTo(Result.ok(phone.orderNumber().value()));

    assertThat(erasure.remaining(List.of(phone.orderNumber().value()), null, ErasureTarget.BOTH))
        .isEqualTo(Result.ok(List.of()));
    String row =
        jdbc.queryForObject(
            "select t::text from ordering.customer_order t where order_number = ?",
            String.class,
            phone.orderNumber().value());
    assertThat(row).doesNotContain("例 電話子", "000-0000-0101", "例 花子", "東京都", "ひみつ");
    assertThat(row).contains("春の花束");
  }
}
