package com.bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.catalog.screen.BouquetRegistration;
import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.catalog.screen.ItemRegistration;
import com.bouquet.ordering.screen.OrderEntry;
import com.bouquet.ordering.screen.OrderingScreen;
import com.bouquet.ordering.screen.PlacedOrder;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HeldChange;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestShop;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 商品の修正と販売停止が、確定と受注にどう効くかを確かめます（BR13.4、BR14.5、BR15.2、NFR8.19、NFR8.20、NFR8.24）。 */
@Tag("u3")
class StoppedBouquetOrderTest extends DatabaseTest {

  @Autowired private CatalogScreen catalog;
  @Autowired private OrderingScreen ordering;
  @Autowired private TestAccounts testAccounts;
  @Autowired private TestShop shop;

  private SessionToken staff;
  private SessionToken customer;
  private String bouquetId;

  @BeforeEach
  void スタッフと得意先がログインし_花束が_1_つある() {
    staff = testAccounts.loggedInStaff(Role.values());
    customer = testAccounts.loggedInCustomer();
    bouquetId = String.valueOf(shop.bouquet("春の花束", 3000));
  }

  @Test
  void 販売停止の後の確定は断り_表は変わらず_販売中に戻せば同じ番号で確定できる() {
    String key = newKey();
    valueOf(catalog.changeSaleStatus(staff, bouquetId, "STOPPED"));
    List<String> before = orderRows();

    assertThat(place(key)).isEqualTo(Result.refused(RefusalReason.BOUQUET_STOPPED));
    assertThat(orderRows()).isEqualTo(before).hasSize(1);

    valueOf(catalog.changeSaleStatus(staff, bouquetId, "ON_SALE"));
    assertThat(place(key)).isInstanceOf(Result.Ok.class);
  }

  @Test
  void 入力と確定用の番号の誤りは_販売停止より先に調べる() {
    valueOf(catalog.changeSaleStatus(staff, bouquetId, "STOPPED"));

    assertThat(
            ordering
                .placeWebOrder(customer, newKey(), entry(""))
                .refusedFor(RefusalReason.INVALID_INPUT))
        .isTrue();
    assertThat(place("知らない番号").refusedFor(RefusalReason.INVALID_INPUT)).isTrue();
  }

  @Test
  void 商品をどう直しても_受け付けた受注は_1_文字も変わらない() {
    valueOf(place(newKey()));
    List<String> before = orderRows();

    valueOf(
        catalog.changeItem(staff, "1", "1", new ItemRegistration("白バラ", "1", "1", "30", "B 園芸")));
    valueOf(
        catalog.changeBouquet(
            staff,
            bouquetId,
            "1",
            new BouquetRegistration(
                "夏の花束", "1", "STOPPED", List.of(new BouquetRegistration.Line("1", "1")))));

    assertThat(orderRows()).isEqualTo(before).hasSizeGreaterThan(2);
  }

  @Test
  void 修正が終わる直前の確定は_修正の前の内容を写す() throws Exception {
    String key = newKey();
    try (var _ =
        new HeldChange(
            jdbc,
            "update catalog.bouquet set name = '夏の花束', price = 1, revision = 2",
            "update catalog.bouquet_component set quantity = 99")) {
      valueOf(place(key));
    }

    assertThat(copiedContents()).containsExactly("春の花束/3000/1:10");
  }

  @Test
  void 修正と確定が重なっても_写した内容は_修正の前か後のどちらかとそろう() throws Exception {
    long second = shop.item("ひまわり");
    for (int turn = 0; turn < 20; turn++) {
      String key = newKey();
      String revision = String.valueOf(turn + 1);
      boolean even = turn % 2 == 0;
      BouquetRegistration change =
          even
              ? registration("夏の花束", "4000", "1", String.valueOf(second))
              : registration("春の花束", "3000", "1");
      try (var executor = Executors.newFixedThreadPool(2)) {
        var changed =
            executor.submit(() -> catalog.changeBouquet(staff, bouquetId, revision, change));
        var placed = executor.submit(() -> place(key));
        valueOf(changed.get());
        valueOf(placed.get());
      }
    }

    assertThat(copiedContents())
        .hasSize(20)
        .containsAnyOf("春の花束/3000/1:10", "夏の花束/4000/1:10,2:10")
        .isSubsetOf("春の花束/3000/1:10", "夏の花束/4000/1:10,2:10");
  }

  private static BouquetRegistration registration(String name, String price, String... itemIds) {
    return new BouquetRegistration(
        name,
        price,
        "ON_SALE",
        Stream.of(itemIds).map(itemId -> new BouquetRegistration.Line(itemId, "10")).toList());
  }

  private String newKey() {
    return valueOf(ordering.issueSubmissionKey(customer)).value();
  }

  private Result<PlacedOrder> place(String key) {
    return ordering.placeWebOrder(customer, key, entry("例 花子"));
  }

  private OrderEntry entry(String recipientName) {
    return new OrderEntry(
        bouquetId, "2026-12-25", recipientName, "東京都例区例町 1-2-3", "000-0000-0002", "");
  }

  /** 受注に写した、名前、価格、構成です。 */
  private List<String> copiedContents() {
    return jdbc.queryForList(
        """
        select o.bouquet_name || '/' || o.price || '/'
          || string_agg(c.item_id || ':' || c.quantity, ',' order by c.line_no)
        from ordering.customer_order o
          join ordering.customer_order_component c on c.order_number = o.order_number
        group by o.order_number
        """,
        String.class);
  }

  private List<String> orderRows() {
    return Stream.of(
            "ordering.customer_order",
            "ordering.customer_order_component",
            "ordering.order_submission")
        .flatMap(table ->
            jdbc
                .queryForList(
                    "select t::text as line from %s t order by line".formatted(table), String.class)
                .stream())
        .toList();
  }

  private static <T> T valueOf(Result<T> result) {
    assertThat(result).isInstanceOf(Result.Ok.class);
    return ((Result.Ok<T>) result).value();
  }
}
