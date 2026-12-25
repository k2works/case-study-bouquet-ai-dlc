package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.OrderCheckResult;
import com.example.bouquet.ordering.application.OrderInput;
import com.example.bouquet.ordering.application.PlacementResult;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 取り消した電話の受注の知らせ（BR45.8、W53、RD68、NFR3.32）。 */
@Tag("u9")
@DisplayName("取り消した電話の受注の知らせ")
class PhoneOrderCancelledNoticeTest extends EntryTestApp {

  private static final String CANCELLED_TEXT =
      " は取り消されています。この内容は受け付けていません。新しく受け付けるときは、「電話の注文を入力する」から入力し直してください";

  @Test
  @DisplayName(
      "受け付けて取り消した電話の受注を placed と resent で開くと、BR45.8 の文を alert で示して操作の場所を移し、同じ印で送り直しても受注は増えない")
  void showsCancelledNotice() {
    // 受け取る側の時計を過去にして、今日以降の受注を残さない（Q18）
    OffsetDateTime now = OffsetDateTime.parse("2005-05-10T10:00:00+09:00");
    at(now, () -> showCancelledNoticeAt(now));
  }

  private Void showCancelledNoticeAt(OffsetDateTime now) {
    String bouquetId =
        registerBouquet("取り消した電話の花束 " + UUID.randomUUID().toString().substring(0, 8), "5");
    EntryClient staff = newClient();
    String name = "phone-cancel-" + UUID.randomUUID().toString().substring(0, 8);
    staff.login(name, registerStaff(name));
    OrderInput input =
        new OrderInput(
            bouquetId,
            now.toLocalDate().plusDays(4).toString(),
            new OrderInput.RecipientInput("見本 電話", "架空県見本市 4-5-6", "000-0000-0002"),
            "",
            new OrderInput.CustomerInput("見本 受付", "000-0000-0003", ""));
    String key = UUID.randomUUID().toString().replace("-", "");
    String number = place(input, key, now);
    ordering.cancelOrder(number, now);
    int before = orders();

    for (String outcome : new String[] {"placed", "resent"}) {
      String page = staff.get("/staff/orders?order=" + number + "&phoneOrder=" + outcome).body();

      assertThat(page)
          .as(outcome)
          .contains(
              "<div class=\"notice error\" tabindex=\"-1\" data-focus-on-load=\"true\" data-drop-address-values=\"phoneOrder differs\" role=\"alert\" data-testid=\"phone-order-notice\"><p>受注 "
                  + number
                  + CANCELLED_TEXT
                  + "</p></div>");
      assertThat(Pattern.compile("data-focus-on-load").matcher(page).results().count())
          .as(outcome)
          .isEqualTo(1);
    }
    assertThat(place(input, key, now)).isEqualTo(number);
    assertThat(orders()).isEqualTo(before);
    return null;
  }

  private String place(OrderInput input, String key, OffsetDateTime now) {
    OrderCheckResult checked = ordering.checkOrder(input, now);
    assertThat(checked).isInstanceOf(OrderCheckResult.Ok.class);
    PlacementResult placed =
        ordering.placeOrder(
            input, ((OrderCheckResult.Ok) checked).quote(), key, OrderChannel.PHONE, now);
    assertThat(placed).isInstanceOf(PlacementResult.Placed.class);
    return ((PlacementResult.Placed) placed).orderNumber();
  }

  private int orders() {
    return database.sql("SELECT COUNT(*) FROM orders").query(Integer.class).single();
  }
}
