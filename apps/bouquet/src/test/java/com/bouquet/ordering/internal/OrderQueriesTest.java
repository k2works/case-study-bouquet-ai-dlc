package com.bouquet.ordering.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.ordering.parts.OutboundDay;
import com.bouquet.ordering.screen.OrderDetail;
import com.bouquet.ordering.screen.OrderListRow;
import com.bouquet.ordering.screen.OrderNumber;
import com.bouquet.ordering.screen.OrderStatus;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestShop;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 受注の一覧、詳細、出庫予定の読み取りを確かめます（BR19.1〜BR19.3、BR20.1、BR22.1、NFR1.17、NFR1.21、NFR8.34）。 */
@Tag("u4")
class OrderQueriesTest extends DatabaseTest {

  @Autowired private OrderQueries queries;
  @Autowired private TestShop shop;

  @BeforeEach
  void 出荷日が_12_月_24_日から_30_日にわたる受注を_120_件入れる() {
    shop.orders(120);
  }

  @Test
  void 一覧は_出荷日の早い順で_同じ日は注文番号の順に_50_件ずつ返す() {
    List<OrderListRow> first = queries.page(OrderCondition.NONE, 50, 0);
    List<OrderListRow> second = queries.page(OrderCondition.NONE, 50, 50);
    List<OrderListRow> third = queries.page(OrderCondition.NONE, 50, 100);

    assertThat(first).hasSize(50);
    assertThat(second).hasSize(50);
    assertThat(third).hasSize(20);
    List<OrderListRow> all = new java.util.ArrayList<>(first);
    all.addAll(second);
    all.addAll(third);
    assertThat(all).extracting(OrderListRow::orderNumber).doesNotHaveDuplicates().hasSize(120);
    assertThat(all)
        .isSortedAccordingTo(
            java.util.Comparator.comparing(OrderListRow::shippingDate)
                .thenComparing(row -> row.orderNumber().value()));
  }

  @Test
  void 行は_受付方法と_写した注文者の氏名と_状態を持つ() {
    jdbc.update(
        "update ordering.customer_order set channel = 'PHONE', customer_id = null"
            + " where order_number = 1");

    OrderListRow row =
        queries.page(new OrderCondition(null, LocalDate.of(2026, 12, 25), null), 50, 0).getFirst();

    assertThat(row.orderNumber()).isEqualTo(new OrderNumber(1));
    assertThat(row.channel()).isEqualTo("電話");
    assertThat(row.ordererName()).isEqualTo("例 太郎");
    assertThat(row.status()).isEqualTo(OrderStatus.ACCEPTED);
    assertThat(queries.page(OrderCondition.NONE, 50, 0))
        .filteredOn(other -> other.orderNumber().value() == 2)
        .extracting(OrderListRow::channel)
        .containsExactly("WEB");
  }

  @Test
  void 絞り込みは_指定した条件のすべてに合う受注だけを返し_全件数も同じ条件で数える() {
    jdbc.update(
        """
        update ordering.customer_order set status = 'CANCELLED',
          cancelled_at = timestamptz '2026-12-21 10:00:00+09',
          cancelled_by_staff_id = 9, cancelled_by_name = '例 スタッフ' where order_number % 2 = 0
        """);
    LocalDate shippingDate = LocalDate.of(2026, 12, 26);

    OrderCondition byShipping = new OrderCondition(null, shippingDate, null);
    OrderCondition byDelivery = new OrderCondition(shippingDate.plusDays(1), null, null);
    OrderCondition byStatus = new OrderCondition(null, null, OrderStatus.CANCELLED);
    OrderCondition all =
        new OrderCondition(shippingDate.plusDays(1), shippingDate, OrderStatus.CANCELLED);

    assertThat(queries.count(OrderCondition.NONE)).isEqualTo(120);
    assertThat(queries.count(byShipping)).isEqualTo(4);
    assertThat(queries.page(byShipping, 50, 0)).hasSize(4);
    assertThat(queries.count(byDelivery)).isEqualTo(4);
    assertThat(queries.count(byStatus)).isEqualTo(60);
    assertThat(queries.page(byStatus, 50, 0))
        .extracting(OrderListRow::status)
        .containsOnly(OrderStatus.CANCELLED);
    assertThat(queries.count(all)).isEqualTo(4);
    assertThat(queries.page(all, 50, 0))
        .extracting(OrderListRow::shippingDate)
        .containsOnly(shippingDate);
    assertThat(queries.count(new OrderCondition(null, LocalDate.of(2030, 1, 1), null))).isZero();
  }

  @Test
  void 一覧の問い合わせは_受注が_120_件でも_9000_件でも_同じ回数である() {
    int few =
        queryCounter.countDuring(() -> {
          queries.count(OrderCondition.NONE);
          queries.page(OrderCondition.NONE, 50, 0);
        });

    shop.orders(8_880);
    assertThat(countOf("ordering.customer_order")).isEqualTo(9_000);
    int many =
        queryCounter.countDuring(() -> {
          queries.count(OrderCondition.NONE);
          queries.page(OrderCondition.NONE, 50, 0);
        });

    assertThat(few).isEqualTo(2);
    assertThat(many).isEqualTo(few);
  }

  @Test
  void 詳細は_注文したときの内容と構成の行を読み_ない番号は空を返す() {
    OrderDetail detail = queries.detail(1).orElseThrow();

    assertThat(detail.orderNumber()).isEqualTo(new OrderNumber(1));
    assertThat(detail.channel()).isEqualTo("WEB");
    assertThat(detail.bouquetName()).isEqualTo("記念日のバラ");
    assertThat(detail.price()).isEqualTo(5000);
    assertThat(detail.composition()).containsExactly(new OrderDetail.Line("赤バラ", 10));
    assertThat(detail.recipient().name()).isEqualTo("例 花子");
    assertThat(detail.message()).isEqualTo("おめでとう");
    assertThat(detail.status()).isEqualTo(OrderStatus.ACCEPTED);
    assertThat(detail.cancelledAt()).isNull();
    assertThat(queries.detail(9_999)).isEmpty();
  }

  @Test
  void 取り消した受注の詳細は_取り消した日時と氏名の写しを持つ() {
    jdbc.update(
        """
        update ordering.customer_order set status = 'CANCELLED',
          cancelled_at = '2026-12-22T09:00:00+09:00', cancelled_by_staff_id = 9,
          cancelled_by_name = '例 スタッフ' where order_number = 1
        """);

    OrderDetail detail = queries.detail(1).orElseThrow();

    assertThat(detail.status()).isEqualTo(OrderStatus.CANCELLED);
    assertThat(detail.cancelledByName()).isEqualTo("例 スタッフ");
    assertThat(detail.cancelledAt()).isNotNull();
  }

  @Test
  void 詳細の問い合わせは_受注と構成の_2_回である() {
    assertThat(queryCounter.countDuring(() -> queries.detail(1))).isEqualTo(2);
  }

  @Test
  void 出庫予定は_取り消していない受注の数量を_出荷日ごとに合計し_両端を含む() {
    jdbc.update("delete from ordering.customer_order_component");
    jdbc.update("update ordering.customer_order set status = 'ACCEPTED'");
    // 出荷日 12/24 は 4 件。1 件の構成は 2 つの単品
    jdbc.update(
        """
        insert into ordering.customer_order_component (order_number, line_no, item_id, item_name, quantity)
        select o.order_number, 0, 1, '赤バラ', 10 from ordering.customer_order o
        where o.shipping_date between '2026-12-24' and '2026-12-26'
        """);
    jdbc.update(
        """
        insert into ordering.customer_order_component (order_number, line_no, item_id, item_name, quantity)
        select o.order_number, 1, 2, 'カスミソウ', 3 from ordering.customer_order o
        where o.shipping_date = '2026-12-24'
        """);
    jdbc.update(
        """
        update ordering.customer_order set status = 'CANCELLED',
          cancelled_at = timestamptz '2026-12-21 10:00:00+09',
          cancelled_by_staff_id = 9, cancelled_by_name = '例 スタッフ'
        where order_number = (select min(order_number) from ordering.customer_order
                              where shipping_date = '2026-12-25')
        """);

    List<OutboundDay> outbound =
        queries.outbound(1, LocalDate.of(2026, 12, 24), LocalDate.of(2026, 12, 26));

    assertThat(outbound)
        .containsExactly(
            new OutboundDay(LocalDate.of(2026, 12, 24), 40),
            new OutboundDay(LocalDate.of(2026, 12, 25), 30),
            new OutboundDay(LocalDate.of(2026, 12, 26), 40));
    assertThat(queries.outbound(2, LocalDate.of(2026, 12, 24), LocalDate.of(2026, 12, 24)))
        .containsExactly(new OutboundDay(LocalDate.of(2026, 12, 24), 12));
  }

  @Test
  void 出庫予定は_該当がなければ空で_終わりの日が始めの日より前でも空である() {
    assertThat(queries.outbound(99, LocalDate.of(2026, 12, 24), LocalDate.of(2026, 12, 30)))
        .isEmpty();
    assertThat(queries.outbound(1, LocalDate.of(2026, 12, 30), LocalDate.of(2026, 12, 24)))
        .isEmpty();
    assertThat(queries.outbound(1, LocalDate.of(2020, 1, 1), LocalDate.of(2020, 1, 2))).isEmpty();
  }
}
