package com.bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bouquet.testing.DatabaseTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;

/** 受注の表が、決まりに反する行を入れないことを確かめます（BR4.3、BR4.5〜BR4.7）。 */
@Tag("u1")
class OrderingSchemaTest extends DatabaseTest {

  @BeforeEach
  void 受注を_1_件入れる() {
    insertOrder(1);
    insertComponent(0);
  }

  @Test
  void 同じ注文番号の受注は入らない() {
    assertThatThrownBy(() -> insertOrder(1)).isInstanceOf(DuplicateKeyException.class);
  }

  @Test
  @Tag("u4")
  void 同じ確定用の番号の受注は入らない() {
    // 同じ番号の受注を 1 件に限る（BR18.2、NFR8.25）
    assertThatThrownBy(() -> insertOrder(2))
        .isInstanceOf(DuplicateKeyException.class)
        .hasMessageContaining("customer_order_submission_key_key");
  }

  @ParameterizedTest
  @Tag("u4")
  @CsvSource({
    "CANCELLED, , , ",
    "CANCELLED, 2026-12-22T09:00:00+09:00, , ",
    "CANCELLED, 2026-12-22T09:00:00+09:00, 7, ",
    "CANCELLED, , 7, 例 花子",
    "ACCEPTED, 2026-12-22T09:00:00+09:00, 7, 例 花子",
    "ACCEPTED, 2026-12-22T09:00:00+09:00, , ",
    "ACCEPTED, , 7, ",
    "ACCEPTED, , , 例 花子"
  })
  void 取消のときだけ_取り消しの_3_項目がそろい_それ以外は組み合わせを断る(String status, String at, Long staffId, String name) {
    assertThatThrownBy(() ->
            jdbc.update(
                """
                update ordering.customer_order set status = ?,
                  cancelled_at = ?::timestamptz, cancelled_by_staff_id = ?, cancelled_by_name = ?
                """,
                status,
                at,
                staffId,
                name))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("customer_order_cancel_consistent");
  }

  @Test
  @Tag("u4")
  void 取り消しの_3_項目がそろっていれば_取消にできる() {
    assertThatCode(this::cancel).doesNotThrowAnyException();
  }

  private void cancel() {
    jdbc.update(
        """
        update ordering.customer_order set status = 'CANCELLED',
          cancelled_at = '2026-12-22T09:00:00+09:00', cancelled_by_staff_id = 7,
          cancelled_by_name = '例 花子'
        """);
  }

  @ParameterizedTest
  @CsvSource({
    "orderer_name,100",
    "orderer_phone,20",
    "bouquet_name,100",
    "recipient_name,100",
    "recipient_address,200",
    "recipient_phone,20",
    "message,1000"
  })
  void 文章は上限まで入り_1_文字超えると入らず_空も入らない(String column, int max) {
    assertThatCode(() -> update(column, "花".repeat(max))).doesNotThrowAnyException();
    assertThatThrownBy(() -> update(column, "花".repeat(max + 1)))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() -> update(column, ""))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @ParameterizedTest
  @CsvSource({
    "orderer_name",
    "orderer_phone",
    "recipient_name",
    "recipient_address",
    "recipient_phone",
    "submission_key",
    "delivery_date",
    "received_at"
  })
  void 必須の項目は省けない(String column) {
    assertThatThrownBy(() -> update(column, null))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void メッセージは省ける() {
    assertThatCode(() -> update("message", null)).doesNotThrowAnyException();
  }

  @Test
  void 出荷日は届け日の前日だけを入れられる() {
    assertThatThrownBy(
            () -> jdbc.update("update ordering.customer_order set shipping_date = '2026-12-25'"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void WEB_の受注には得意先が要り_電話の受注には入れない() {
    assertThatThrownBy(() -> update("customer_id", null))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() -> update("channel", "PHONE"))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatCode(() ->
            jdbc.update("update ordering.customer_order set channel = 'PHONE', customer_id = null"))
        .doesNotThrowAnyException();
  }

  @Test
  void 状態は_2_つの値だけで_構成は受注を指し_行の番号は重ならない() {
    assertThatCode(this::cancel).doesNotThrowAnyException();
    assertThatThrownBy(() -> update("status", "SHIPPED"))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() -> insertComponent(0)).isInstanceOf(DuplicateKeyException.class);
  }

  @Test
  void 確定用の番号は重ならず_発行した相手が要る() {
    insertSubmission("key-1", "CUSTOMER");

    assertThatThrownBy(() -> insertSubmission("key-1", "CUSTOMER"))
        .isInstanceOf(DuplicateKeyException.class);
    assertThatThrownBy(() -> insertSubmission("key-2", "ROBOT"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  private void update(String column, Object value) {
    jdbc.update("update ordering.customer_order set %s = ?".formatted(column), value);
  }

  private void insertOrder(long orderNumber) {
    jdbc.update(
        """
        insert into ordering.customer_order (
          order_number, channel, status, received_at, submission_key, customer_id, orderer_name,
          orderer_phone, bouquet_id, bouquet_name, price, delivery_date, shipping_date,
          recipient_name, recipient_address, recipient_phone, message)
        values (?, 'WEB', 'ACCEPTED', '2026-12-21T10:00:00+09:00', 'key-1', 1, '例 太郎',
          '000-0000-0001', 1, '記念日のバラ', 5000, '2026-12-25', '2026-12-24',
          '例 花子', '東京都例区例町 1-2-3', '000-0000-0002', 'おめでとう')
        """,
        orderNumber);
  }

  private void insertComponent(int lineNo) {
    jdbc.update(
        """
        insert into ordering.customer_order_component
          (order_number, line_no, item_id, item_name, quantity)
        values (1, ?, 1, '赤バラ', 10)
        """,
        lineNo);
  }

  private void insertSubmission(String key, String kind) {
    jdbc.update(
        """
        insert into ordering.order_submission (submission_key, operator_kind, operator_id, issued_at)
        values (?, ?, 1, '2026-12-21T10:00:00+09:00')
        """,
        key,
        kind);
  }
}
