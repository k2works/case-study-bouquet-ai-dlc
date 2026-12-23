package com.bouquet.ordering.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bouquet.ordering.screen.OrderStatus;
import com.bouquet.shared.OperatorKind;
import com.bouquet.testing.BrokenInsert;
import com.bouquet.testing.Concurrently;
import com.bouquet.testing.DatabaseTest;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 受注の書き込みを確かめます（BR18.2、BR21.1〜BR21.3、NFR8.25〜NFR8.27、NFR1.23、NFR1.24）。
 *
 * <p>データベースは本物です。同時の操作は、実際に同時に動かします。
 */
@Tag("u4")
class OrderWritesTest extends DatabaseTest {

  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-21T10:00:00+09:00");

  @Autowired private OrderWrites writes;
  @Autowired private OrderSubmissionStore submissions;
  @Autowired private TransactionTemplate transaction;

  @Test
  void 受注と構成を書き_注文番号と_新しく作ったことを返す() {
    OrderWrites.Placed placed = place("key-1");

    assertThat(placed).isEqualTo(new OrderWrites.Placed(1, true));
    assertThat(
            jdbc.queryForList(
                "select item_name || ':' || quantity from ordering.customer_order_component"
                    + " order by line_no",
                String.class))
        .containsExactly("カスミソウ:3", "赤バラ:10");
  }

  @Test
  void 同じ番号の_2_件目は_0_行になり_最初の注文番号と_作っていないことを返す() {
    place("key-1");

    OrderWrites.Placed second = place("key-1");

    assertThat(second).isEqualTo(new OrderWrites.Placed(1, false));
    assertThat(countOf("ordering.customer_order")).isEqualTo(1);
    assertThat(countOf("ordering.customer_order_component")).isEqualTo(2);
  }

  @Test
  void 同時に_10_件届いても_受注は_1_件だけで_全員が最初の注文番号を受け取る() throws Exception {
    List<OrderWrites.Placed> results =
        Concurrently.run(10, () -> transaction.execute(status -> writes.place(order("key-1"))));

    assertThat(results).filteredOn(OrderWrites.Placed::created).hasSize(1);
    assertThat(results)
        .extracting(OrderWrites.Placed::orderNumber)
        .containsOnly(results.getFirst().orderNumber());
    assertThat(countOf("ordering.customer_order")).isEqualTo(1);
    assertThat(countOf("ordering.customer_order_component")).isEqualTo(2);
  }

  @Test
  void 構成の行の途中で失敗したら_受注も残らない() {
    try (var _ = new BrokenInsert(jdbc, "ordering.customer_order_component", "new.line_no = 1")) {
      assertThatThrownBy(
              () -> transaction.executeWithoutResult(status -> writes.place(order("key-1"))))
          .isInstanceOf(RuntimeException.class);
    }

    assertThat(countOf("ordering.customer_order")).isZero();
    assertThat(countOf("ordering.customer_order_component")).isZero();
  }

  @Test
  void 確定用の番号から_受注の注文番号と得意先を読む() {
    place("key-1");

    assertThat(writes.findBySubmissionKey("key-1"))
        .contains(new OrderWrites.SubmittedOrder(1, 7L, OrderChannel.WEB));
    assertThat(writes.findBySubmissionKey("key-2")).isEmpty();
  }

  @Test
  void 取り消しは_1_回の命令で_状態と_3_項目だけを書く() {
    place("key-1");
    String before = copiedContents();

    int changed = writes.cancel(1, NOW.plusDays(1), 9, "例 スタッフ", LocalDate.of(2026, 12, 23));

    assertThat(changed).isEqualTo(1);
    assertThat(
            jdbc.queryForMap(
                "select status, cancelled_at, cancelled_by_staff_id, cancelled_by_name"
                    + " from ordering.customer_order"))
        .containsEntry("status", "CANCELLED")
        .containsEntry("cancelled_by_staff_id", 9L)
        .containsEntry("cancelled_by_name", "例 スタッフ");
    assertThat(copiedContents()).isEqualTo(before);
  }

  @Test
  void 取り消しは_すでに取消か_今日が出荷日以降なら_0_行で何も書かない() {
    place("key-1");
    place("key-2");
    LocalDate shippingDate = LocalDate.of(2026, 12, 24);

    assertThat(writes.cancel(1, NOW, 9, "例 スタッフ", shippingDate)).isZero();
    assertThat(writes.cancel(2, NOW, 9, "例 スタッフ", shippingDate.minusDays(1))).isEqualTo(1);
    assertThat(writes.cancel(2, NOW, 9, "例 スタッフ", shippingDate.minusDays(1))).isZero();
    assertThat(writes.cancel(999, NOW, 9, "例 スタッフ", shippingDate.minusDays(1))).isZero();

    assertThat(writes.stateOf(1))
        .contains(new OrderWrites.State(OrderStatus.ACCEPTED, shippingDate));
    assertThat(writes.stateOf(2))
        .contains(new OrderWrites.State(OrderStatus.CANCELLED, shippingDate));
    assertThat(writes.stateOf(999)).isEqualTo(Optional.empty());
  }

  @Test
  void 同時に取り消しても_1_件だけが成功する() throws Exception {
    place("key-1");

    List<Integer> changed =
        Concurrently.run(
            10,
            () ->
                transaction.execute(
                    status -> writes.cancel(1, NOW, 9, "例 スタッフ", LocalDate.of(2026, 12, 23))));

    assertThat(changed).containsExactlyInAnyOrder(1, 0, 0, 0, 0, 0, 0, 0, 0, 0);
  }

  @Test
  void 古い確定用の番号だけを消し_受注は変えない() {
    submissions.add(new OrderSubmission("old", OperatorKind.CUSTOMER, 7, NOW.minusHours(25)));
    submissions.add(new OrderSubmission("edge", OperatorKind.CUSTOMER, 7, NOW.minusHours(24)));
    submissions.add(new OrderSubmission("new", OperatorKind.CUSTOMER, 7, NOW.minusHours(1)));
    place("old");
    String before = copiedContents();

    int deleted = submissions.purgeIssuedBefore(NOW.minusHours(24));

    assertThat(deleted).isEqualTo(1);
    assertThat(submissions.find("old")).isEmpty();
    assertThat(submissions.find("edge")).isPresent();
    assertThat(submissions.find("new")).isPresent();
    assertThat(copiedContents()).isEqualTo(before);
  }

  private String copiedContents() {
    return String.join(
        "|",
        jdbc.queryForList(
            "select (to_jsonb(t) - 'status' - 'cancelled_at' - 'cancelled_by_staff_id'"
                + " - 'cancelled_by_name')::text from ordering.customer_order t",
            String.class));
  }

  private OrderWrites.Placed place(String key) {
    return transaction.execute(status -> writes.place(order(key)));
  }

  private static CustomerOrder order(String key) {
    return new CustomerOrder(
        null,
        OrderChannel.WEB,
        OrderStatus.ACCEPTED,
        NOW,
        key,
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
        null);
  }
}
