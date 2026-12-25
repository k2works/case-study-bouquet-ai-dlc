package com.example.bouquet.gateway;

import static com.example.bouquet.gateway.EntryClient.hiddenFields;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** S7 の 3 つの操作は、形の違う送り直しの印を断り、Ordering を呼ばない（BR39.2、SD44、NFR7.36、NFR11.29）。 */
@Tag("u8")
@DisplayName("S7 の送り直しの印の確かめ")
class PhoneOrderKeyTest extends EntryTestApp {

  private static final String NEW = "/staff/phone-orders/new";

  /** 形の違う印。null は欄を送らないことを表す。 */
  private static final List<String> MALFORMED =
      Arrays.asList(
          "",
          null,
          "0123456789abcdef0123456789abcde",
          "0123456789abcdef0123456789abcdef0",
          "0123456789ABCDEF0123456789ABCDEF",
          "0123456789abcdef0123456789abcdeg",
          " 0123456789abcdef0123456789abcdef");

  private EntryClient staff;
  private String bouquetId;

  @BeforeEach
  void prepare() {
    bouquetId = registerBouquet("電話で印を壊す花束 " + UUID.randomUUID(), "5");
    staff = newClient();
    String name = "phone-key-" + UUID.randomUUID().toString().substring(0, 8);
    staff.login(name, registerStaff(name));
  }

  @Test
  @DisplayName("確認、戻る、受け付けに形の違う印を送ると、どれも 400 で、受注が増えず、記録には欄の名前だけが残る（Q4）")
  void refusesMalformedKeys() {
    int ordersBefore = orders();
    int before = log().length();

    for (String key : MALFORMED) {
      for (String address :
          List.of(
              "/staff/phone-orders/check",
              "/staff/phone-orders/edit",
              "/staff/phone-orders/place")) {
        HttpResponse<String> response = staff.post(address, fields(key));
        assertThat(response.statusCode()).as(address + " " + key).isEqualTo(400);
      }
    }

    String written = log().substring(before);
    assertThat(orders()).isEqualTo(ordersBefore);
    assertThat(count(written, "op=checkOrder kind=malformed fields=submissionKey\\R")).isEqualTo(7);
    assertThat(count(written, "op=editOrder kind=malformed fields=submissionKey\\R")).isEqualTo(7);
    assertThat(count(written, "op=placeOrder kind=malformed fields=submissionKey channel=phone\\R"))
        .isEqualTo(7);
    assertThat(written)
        .doesNotContain(
            "0123456789", "abcdeg", "op=checkOrder kind=done", "op=placeOrder kind=done");
  }

  private Map<String, String> fields(String key) {
    Map<String, String> sent = new LinkedHashMap<>(hiddenFields(staff.get(NEW).body()));
    sent.remove("submissionKey");
    if (key != null) {
      sent.put("submissionKey", key);
    }
    sent.put("bouquetId", bouquetId);
    sent.put("deliveryDate", "");
    sent.put("recipientName", "見本 印子");
    sent.put("_csrf", staff.csrf(NEW));
    return sent;
  }

  private int orders() {
    return database.sql("SELECT COUNT(*) FROM orders").query(Integer.class).single();
  }

  private static long count(String written, String pattern) {
    return Pattern.compile(pattern).matcher(written).results().count();
  }
}
