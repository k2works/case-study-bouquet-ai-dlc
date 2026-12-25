package com.bouquet.ordering;

import static com.bouquet.ordering.PhoneScenes.ORDERER_NAME;
import static com.bouquet.ordering.PhoneScenes.ORDERER_PHONE;
import static com.bouquet.ordering.PhoneScenes.entry;
import static com.bouquet.ordering.PhoneScenes.value;
import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.ordering.screen.OrderDetail;
import com.bouquet.ordering.screen.OrderingScreen;
import com.bouquet.ordering.screen.PlacedOrder;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestClock;
import com.bouquet.testing.TestShop;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 電話注文の確定用の番号の発行と、登録の中身を確かめます（BR38.1、BR38.6、NFR8.65）。 */
@Tag("u8")
class PhoneOrderTest extends DatabaseTest {

  @Autowired private OrderingScreen ordering;
  @Autowired private TestAccounts accounts;
  @Autowired private TestShop shop;

  private SessionToken clerk;
  private long bouquetId;

  @BeforeEach
  void 受注スタッフがログインし_花束を用意する() {
    clerk = accounts.loggedInStaff(Role.ORDER_CLERK);
    bouquetId = shop.bouquet("春の花束", 5000);
  }

  /** 時計を進め、ログインの期限が切れないように、最後の操作の日時も進めます。 */
  private void travelTo(OffsetDateTime moment) {
    testClock.set(moment);
    jdbc.update("update accounts.login_session set last_activity_at = ?", moment);
  }

  @Test
  void 受注スタッフに発行した番号は_スタッフの記録として残り_24_時間ちょうどまで使える() {
    String key = value(ordering.issuePhoneSubmissionKey(clerk)).value();

    Map<String, Object> row =
        jdbc.queryForMap(
            "select operator_kind, operator_id from ordering.order_submission"
                + " where submission_key = ?",
            key);
    assertThat(row).containsEntry("operator_kind", "STAFF");
    travelTo(TestClock.DEFAULT_NOW.plusHours(24));
    assertThat(ordering.placePhoneOrder(clerk, key, entry(bouquetId, "2026-12-25")))
        .isInstanceOf(Result.Ok.class);
  }

  @Test
  void 発行から_24_時間を過ぎた番号は断り_何も保存しない() {
    String key = value(ordering.issuePhoneSubmissionKey(clerk)).value();
    travelTo(TestClock.DEFAULT_NOW.plusHours(24).plusSeconds(1));

    assertThat(ordering.placePhoneOrder(clerk, key, entry(bouquetId, "2026-12-25")))
        .isEqualTo(Result.invalid(List.of(new FieldError("submissionKey", FieldReason.FORMAT))));
    assertThat(countOf("ordering.customer_order")).isZero();
  }

  @Test
  void 受注スタッフ以外は_番号の発行も登録も_役割ごとの理由で断られ_何も変わらない() {
    String key = value(ordering.issuePhoneSubmissionKey(clerk)).value();
    int issued = countOf("ordering.order_submission");
    SessionToken customer = accounts.loggedInCustomer();
    SessionToken florist = accounts.loggedInStaff(Role.FLORIST);
    SessionToken purchaser = accounts.loggedInStaff(Role.PURCHASER);
    SessionToken stopped = accounts.loggedInStaff(Role.ORDER_CLERK);
    jdbc.update(
        "update accounts.staff_member set active = false"
            + " where staff_id = (select max(staff_id) from accounts.staff_member)");
    SessionToken expiring = accounts.loggedInStaff(Role.ORDER_CLERK);
    Map<SessionToken, RefusalReason> expected =
        Map.of(
            SessionToken.NONE,
            RefusalReason.NOT_LOGGED_IN,
            customer,
            RefusalReason.STAFF_ONLY,
            florist,
            RefusalReason.ROLE_MISSING,
            purchaser,
            RefusalReason.ROLE_MISSING,
            stopped,
            RefusalReason.NOT_LOGGED_IN);

    expected.forEach((token, reason) -> {
      assertThat(ordering.issuePhoneSubmissionKey(token)).isEqualTo(Result.refused(reason));
      assertThat(ordering.placePhoneOrder(token, key, entry(bouquetId, "2026-12-25")))
          .isEqualTo(Result.refused(reason));
    });
    testClock.set(TestClock.DEFAULT_NOW.plusHours(3));
    assertThat(ordering.issuePhoneSubmissionKey(expiring))
        .isEqualTo(Result.refused(RefusalReason.SESSION_EXPIRED));
    assertThat(ordering.placePhoneOrder(expiring, key, entry(bouquetId, "2026-12-25")))
        .isEqualTo(Result.refused(RefusalReason.SESSION_EXPIRED));
    assertThat(countOf("ordering.customer_order")).isZero();
    assertThat(countOf("ordering.order_submission")).isEqualTo(issued);
  }

  @Test
  void 登録した受注は_電話で_会員の番号がなく_受注済で_出荷日は届け日の前日になる() {
    PlacedOrder placed =
        value(
            ordering.placePhoneOrder(
                clerk,
                value(ordering.issuePhoneSubmissionKey(clerk)).value(),
                entry(bouquetId, "2026-12-25")));

    assertThat(placed.created()).isTrue();
    Map<String, Object> row = jdbc.queryForMap("select * from ordering.customer_order");
    assertThat(row)
        .containsEntry("channel", "PHONE")
        .containsEntry("status", "ACCEPTED")
        .containsEntry("customer_id", null)
        .containsEntry("orderer_name", ORDERER_NAME)
        .containsEntry("orderer_phone", ORDERER_PHONE)
        .containsEntry("recipient_name", "例 花子")
        .containsEntry("bouquet_name", "春の花束")
        .containsEntry("price", 5000)
        .containsEntry("delivery_date", java.sql.Date.valueOf("2026-12-25"))
        .containsEntry("shipping_date", java.sql.Date.valueOf("2026-12-24"));
    assertThat(countOf("ordering.customer_order_component")).isEqualTo(1);
  }

  @Test
  void 注文した人の氏名と電話番号は_前後の空白を取り除いて写し_花束は_登録のとき読んだ内容を写す() {
    String key = value(ordering.issuePhoneSubmissionKey(clerk)).value();
    var padded =
        new com.bouquet.ordering.screen.PhoneOrderEntry(
            "  例 電話子　", " 000-0000-0101 ", entry(bouquetId, "2026-12-25").order());
    jdbc.update("update catalog.bouquet set name = '夏の花束', price = 7000");

    PlacedOrder placed = value(ordering.placePhoneOrder(clerk, key, padded));

    OrderDetail detail = value(ordering.orderDetail(clerk, placed.orderNumber()));
    assertThat(detail.bouquetName()).isEqualTo("夏の花束");
    assertThat(detail.price()).isEqualTo(7000);
    assertThat(detail.composition()).extracting(OrderDetail.Line::itemName).hasSize(1);
    assertThat(
            jdbc.queryForObject("select orderer_name from ordering.customer_order", String.class))
        .isEqualTo(ORDERER_NAME);
  }

  @Test
  void 花材が足りない見込みでも_受け付ける() {
    jdbc.update("update catalog.bouquet_component set quantity = 9999");

    assertThat(
            ordering.placePhoneOrder(
                clerk,
                value(ordering.issuePhoneSubmissionKey(clerk)).value(),
                entry(bouquetId, "2026-12-25")))
        .isInstanceOf(Result.Ok.class);
  }

  @Test
  void 入力に誤りがあれば_受注を作らず_欄ごとの理由を返す() {
    var broken =
        new com.bouquet.ordering.screen.PhoneOrderEntry(
            "", "", entry(bouquetId, "2026-12-25").order());

    assertThat(
            ordering.placePhoneOrder(
                clerk, value(ordering.issuePhoneSubmissionKey(clerk)).value(), broken))
        .isEqualTo(
            Result.invalid(
                List.of(
                    new FieldError("orderer.name", FieldReason.EMPTY),
                    new FieldError("orderer.phone", FieldReason.EMPTY))));
    assertThat(countOf("ordering.customer_order")).isZero();
  }
}
