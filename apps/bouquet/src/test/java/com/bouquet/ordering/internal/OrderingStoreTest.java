package com.bouquet.ordering.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.ordering.screen.OrderListRow;
import com.bouquet.ordering.screen.OrderNumber;
import com.bouquet.ordering.screen.OrderStatus;
import com.bouquet.shared.OperatorKind;
import com.bouquet.testing.Concurrently;
import com.bouquet.testing.DatabaseTest;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 確定用の番号と受注の保存と読み出し、注文番号、一覧を確かめます（BR4.3、BR4.7、BR4.9、NFR8.3）。 */
@Tag("u1")
class OrderingStoreTest extends DatabaseTest {

  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-21T10:00:00+09:00");

  /** 同じ確定用の番号の受注は入らないので（BR18.2）、受注ごとに別の番号を使います。 */
  private static final AtomicLong KEYS = new AtomicLong();

  @Autowired private CustomerOrderRepository orders;
  @Autowired private OrderSubmissionStore submissions;

  @Test
  void 確定用の番号の発行の記録を_保存して読み出せる() {
    submissions.add(new OrderSubmission("key-1", OperatorKind.CUSTOMER, 7, NOW));

    assertThat(submissions.find("key-1"))
        .hasValueSatisfying(found -> {
          assertThat(found.operatorKind()).isEqualTo(OperatorKind.CUSTOMER);
          assertThat(found.operatorId()).isEqualTo(7);
          assertThat(found.issuedAt()).isAtSameInstantAs(NOW);
        });
    assertThat(submissions.find("key-2")).isEmpty();
  }

  @Test
  void 受注を構成とともに保存し_注文番号で読み出せる() {
    CustomerOrder saved = orders.save(order("お誕生日おめでとう"));

    CustomerOrder found = orders.findById(saved.orderNumber()).orElseThrow();
    assertThat(found).usingRecursiveComparison().ignoringFields("receivedAt").isEqualTo(saved);
    assertThat(found.receivedAt()).isAtSameInstantAs(NOW);
    assertThat(found.composition())
        .containsExactly(
            new CustomerOrderComponent(2, "カスミソウ", 3), new CustomerOrderComponent(1, "赤バラ", 10));
  }

  @Test
  void 注文番号は_1_から順に増える() {
    assertThat(orders.save(order(null)).orderNumber()).isEqualTo(1);
    assertThat(orders.save(order(null)).orderNumber()).isEqualTo(2);
  }

  @Test
  void 同時に_20_件届いても_注文番号が重ならず_20_件とも残る() throws InterruptedException {
    List<Long> numbers = Concurrently.run(20, () -> orders.save(order(null)).orderNumber());

    assertThat(numbers)
        .containsExactlyInAnyOrderElementsOf(LongStream.rangeClosed(1, 20).boxed().toList());
    assertThat(orders.count()).isEqualTo(20);
  }

  @Test
  void 受注の一覧は_注文番号の順に_画面に出す項目を返す() {
    orders.save(order("お誕生日おめでとう"));
    orders.save(order(null));

    assertThat(orders.findListRows())
        .extracting(OrderListRow::orderNumber)
        .containsExactly(new OrderNumber(1), new OrderNumber(2));
    assertThat(orders.findListRows().getFirst())
        .isEqualTo(
            new OrderListRow(
                new OrderNumber(1),
                "WEB",
                "例 太郎",
                "記念日のバラ",
                "例 花子",
                LocalDate.of(2026, 12, 24),
                LocalDate.of(2026, 12, 25),
                OrderStatus.ACCEPTED));
  }

  @Test
  void 一覧の問い合わせは_1_件でも_20_件でも_1_回である() {
    orders.save(order(null));
    assertThat(queryCounter.countDuring(orders::findListRows)).isEqualTo(1);

    IntStream.rangeClosed(2, 20).forEach(i -> orders.save(order(null)));
    assertThat(queryCounter.countDuring(orders::findListRows)).isEqualTo(1);
    assertThat(orders.findListRows()).hasSize(20);
  }

  private static CustomerOrder order(String message) {
    return new CustomerOrder(
        null,
        OrderChannel.WEB,
        OrderStatus.ACCEPTED,
        NOW,
        "key-" + KEYS.incrementAndGet(),
        7L,
        "例 太郎",
        "000-0000-0001",
        1,
        "記念日のバラ",
        5000,
        List.of(
            new CustomerOrderComponent(2, "カスミソウ", 3), new CustomerOrderComponent(1, "赤バラ", 10)),
        LocalDate.of(2026, 12, 25),
        LocalDate.of(2026, 12, 24),
        "例 花子",
        "東京都例区例町 1-2-3",
        "000-0000-0002",
        message);
  }
}
