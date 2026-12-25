package com.example.bouquet.gateway;

import static com.example.bouquet.gateway.EntryClient.csrfIn;
import static com.example.bouquet.gateway.EntryClient.hiddenFields;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 得意先の画面には、取り消しの操作を置かない（BR46.1、SD53、NFR7.42、AC7.1.5）。 */
@Tag("u9")
@DisplayName("得意先の画面に取り消しがないこと")
class StorefrontCancelAbsenceTest extends EntryTestApp {

  /** 「取り消」を含む文字のボタンかリンク。 */
  private static final Pattern CANCEL_CONTROL =
      Pattern.compile("<(button|a)\\b[^>]*>[^<]*取り消[^<]*</\\1>");

  @Test
  @DisplayName("C1 から C4 の答えに、「取り消」の文字のボタンとリンクがない")
  void hasNoCancelControl() {
    // 受け取る側の時計を過去にして、今日以降の受注を残さない（Q18）
    OffsetDateTime now = OffsetDateTime.parse("2005-07-10T10:00:00+09:00");
    at(now, () -> checkPagesAt(now.toLocalDate()));
  }

  private Void checkPagesAt(LocalDate today) {
    String bouquetId =
        registerBouquet("得意先の取り消しを見る花束 " + UUID.randomUUID().toString().substring(0, 8), "5");
    EntryClient customer = newClient();
    String entry = "/order?bouquetId=" + bouquetId;

    String bouquets = customer.get("/").body();
    String entryPage = customer.get(entry).body();
    Map<String, String> sent = new LinkedHashMap<>(hiddenFields(entryPage));
    sent.put("deliveryDate", today.plusDays(3).toString());
    sent.put("recipientName", "見本 届け先");
    sent.put("recipientAddress", "架空県見本市 1-1-1");
    sent.put("recipientPhone", "000-0000-0021");
    sent.put("message", "");
    sent.put("customerName", "見本 注文者");
    sent.put("customerPhone", "000-0000-0022");
    sent.put("customerEmail", "");
    sent.put("_csrf", csrfIn(entryPage));
    String confirmation = customer.post("/order/confirm", sent).body();
    assertThat(confirmation).contains("action=\"/order/place\"");
    Map<String, String> placing = new LinkedHashMap<>(hiddenFields(confirmation));
    placing.put("_csrf", csrfIn(confirmation));
    HttpResponse<String> placed = customer.post("/order/place", placing);
    String completion =
        placed.statusCode() == 303 ? customer.get(location(placed)).body() : placed.body();
    assertThat(completion).containsPattern("A-[0-9]{4,9}");

    for (String page : List.of(bouquets, entryPage, confirmation, completion)) {
      assertThat(CANCEL_CONTROL.matcher(page).find()).isFalse();
      assertThat(page).doesNotContain("/staff/orders/cancel");
    }
    return null;
  }
}
