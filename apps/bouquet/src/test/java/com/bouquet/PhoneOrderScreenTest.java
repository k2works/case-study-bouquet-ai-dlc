package com.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.shared.Role;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HttpBrowser;
import com.bouquet.testing.HttpBrowser.Page;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestShop;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 電話注文の画面（S-12）、S-03 のボタン、S-11 の注意書きを、HTTP
 * で確かめます（BR38、NFR2.26〜NFR2.28、NFR5.44、NFR5.47、NFR5.48、NFR8.68）。
 */
@Tag("u8")
class PhoneOrderScreenTest extends DatabaseTest {

  private static final String PHONE = "/staff/orders/phone";
  private static final String BOTH_SENTENCE_STOPPED = "この花束は、販売を停止しました。";

  @Autowired private TestAccounts accounts;
  @Autowired private TestShop shop;

  private HttpBrowser clerk;
  private long bouquetId;

  @BeforeEach
  void 受注スタッフがログインし_花束を用意する() {
    clerk = new HttpBrowser(port).withSession(accounts.loggedInStaff(Role.ORDER_CLERK));
    bouquetId = shop.bouquet("春の花束", 5000);
  }

  private String[] entry(String key, String... changes) {
    String[] base = {
      "submissionKey", key,
      "orderer.name", "例 電話子",
      "orderer.phone", "000-0000-0101",
      "bouquetId", String.valueOf(bouquetId),
      "deliveryDate", "2026-12-25",
      "recipientName", "例 花子",
      "recipientAddress", "東京都例区例町 1-2-3",
      "recipientPhone", "000-0000-0002",
      "message", "ひみつのお祝い"
    };
    for (int i = 0; i < changes.length; i += 2) {
      for (int j = 0; j < base.length; j += 2) {
        if (base[j].equals(changes[i])) {
          base[j + 1] = changes[i + 1];
        }
      }
    }
    return base;
  }

  private String openKey() {
    return clerk.get(PHONE).field("submissionKey");
  }

  @Test
  void 受注一覧に_電話注文を登録するボタンが出る() {
    Page page = clerk.get("/staff/orders");

    assertThat(page.status()).isEqualTo(200);
    assertThat(page.body()).contains("data-testid=\"phone-order-open\"", "電話注文を登録する");
    assertThat(page.body()).contains("href=\"/staff/orders/phone\"");
  }

  @Test
  void 電話注文の画面には_販売中の花束だけが選択欄に出て_確定用の番号が隠れた欄にある() {
    long stopped = shop.bouquet("休止中の花束", 3000);
    jdbc.update("update catalog.bouquet set sale_status = 'STOPPED' where bouquet_id = ?", stopped);

    Page page = clerk.get(PHONE);

    assertThat(page.status()).isEqualTo(200);
    assertThat(page.body())
        .contains("春の花束", "name=\"orderer.name\"", "name=\"orderer.phone\"", "name=\"_csrf\"")
        .contains("花束を選んでから登録すると、届けられる最短の日と最長の日が分かります")
        .doesNotContain("休止中の花束");
    assertThat(page.field("submissionKey")).isNotBlank();
    assertThat(page.body()).containsPattern("<form[^>]*method=\"post\"");
  }

  @Test
  void 販売中の花束がないときは_その旨を出し_登録の欄を出さない() {
    jdbc.update("update catalog.bouquet set sale_status = 'STOPPED'");

    Page page = clerk.get(PHONE);

    assertThat(page.status()).isEqualTo(200);
    assertThat(page.body())
        .contains("販売中の花束がありません", "data-testid=\"no-bouquets\"")
        .doesNotContain("data-testid=\"register\"");
  }

  @Test
  void 登録すると_注文番号の受注の詳細を開き_電話の受注として読み合わせられる() {
    String key = openKey();

    Page placed = clerk.post(PHONE, entry(key));

    assertThat(placed.status()).isEqualTo(302);
    assertThat(placed.location()).isEqualTo("/staff/orders/00001");
    assertThat(placed.location()).doesNotContain("電話子", key);
    Page detail = clerk.get(placed.location());
    assertThat(detail.body())
        .contains("電話", "例 電話子", "000-0000-0101", "春の花束", "例 花子")
        .doesNotContain("先に登録済み");
    assertThat(countOf("ordering.customer_order")).isEqualTo(1);
  }

  @Test
  void 入力の誤りは_欄の下に出て_入力が残り_最初の誤りの欄に位置が移る() {
    String key = openKey();

    Page page =
        clerk.post(
            PHONE, entry(key, "orderer.name", "", "orderer.phone", "", "message", "あ".repeat(201)));

    assertThat(page.status()).isEqualTo(422);
    assertThat(page.body())
        .contains(
            "3 か所を直してください。", "お名前を入力してください。", "電話番号を入力してください。", "200 文字以内で入力してください。今は 201 文字です。");
    assertThat(page.body()).containsPattern("(?s)id=\"orderer.name\"[^>]*autofocus");
    assertThat(page.field("recipientName")).isEqualTo("例 花子");
    assertThat(page.field("submissionKey")).isEqualTo(key);
    assertThat(countOf("ordering.customer_order")).isZero();
  }

  @Test
  void 範囲の外の届け日は_最短と最長の日を示す() {
    Page early = clerk.post(PHONE, entry(openKey(), "deliveryDate", "2026-12-23"));
    Page late = clerk.post(PHONE, entry(openKey(), "deliveryDate", "2027-03-22"));

    assertThat(early.status()).isEqualTo(422);
    assertThat(early.body()).contains("この花束を届けられる最短の日は", "12");
    assertThat(late.body()).contains("届け日は", "までで選んでください。");
  }

  @Test
  void 届け日を選べない花束は_その旨の文を出し_入力を残す() {
    jdbc.update("update catalog.item set lead_time_days = 90");

    Page page = clerk.post(PHONE, entry(openKey()));

    assertThat(page.status()).isEqualTo(422);
    assertThat(page.body()).contains("この花束は、今は届け日を選べません。花材の入荷を待つか、別の花束を選んでください。");
    assertThat(page.field("orderer.name")).isEqualTo("例 電話子");
    assertThat(countOf("ordering.customer_order")).isZero();
  }

  @Test
  void 開いた後に販売停止になった花束は_停止の文と選び直すリンクを出し_入力を残す() {
    String key = openKey();
    jdbc.update("update catalog.bouquet set sale_status = 'STOPPED'");

    Page page = clerk.post(PHONE, entry(key));

    assertThat(page.status()).isEqualTo(422);
    assertThat(page.body()).contains(BOTH_SENTENCE_STOPPED, "data-testid=\"choose-again\"");
    assertThat(page.field("orderer.name")).isEqualTo("例 電話子");
    assertThat(countOf("ordering.customer_order")).isZero();
  }

  @Test
  void 期限が切れた番号は_画面を開き直すよう案内し_入力を残す() {
    Page page = clerk.post(PHONE, entry("発行していない番号"));

    assertThat(page.status()).isEqualTo(422);
    assertThat(page.body()).contains("この画面を開き直してください。");
    assertThat(page.field("recipientName")).isEqualTo("例 花子");
  }

  @Test
  void 戻って送り直すと_受注は_1_件のまま_書き換えは保存されず_S11_に注意書きが一度だけ出る() {
    String key = openKey();
    clerk.post(PHONE, entry(key));

    Page again = clerk.post(PHONE, entry(key, "orderer.name", "例 別の人", "recipientName", "例 別宛"));

    assertThat(again.status()).isEqualTo(302);
    assertThat(again.location()).isEqualTo("/staff/orders/00001");
    assertThat(again.location()).doesNotContain("duplicate", "notice");
    Page detail = clerk.get(again.location());
    assertThat(detail.body())
        .contains("この注文は、先に登録済みです。送り直した内容は保存されていません。内容を直すときは、この注文を取り消して、登録し直してください。", "例 電話子")
        .doesNotContain("例 別の人", "例 別宛");
    assertThat(clerk.get(again.location()).body()).doesNotContain("先に登録済み");
    assertThat(countOf("ordering.customer_order")).isEqualTo(1);
    assertThat(again.setCookies()).noneMatch(cookie -> cookie.contains("JSESSIONID"));
  }

  @Test
  void 注意書きは_新しい注文の詳細には出ない() {
    String key = openKey();
    clerk.post(PHONE, entry(key));
    clerk.post(PHONE, entry(key));
    Page next = clerk.post(PHONE, entry(openKey(), "deliveryDate", "2026-12-26"));

    assertThat(next.location()).isEqualTo("/staff/orders/00002");
    assertThat(clerk.get(next.location()).body()).doesNotContain("先に登録済み");
  }

  @Test
  void 個人情報はアドレスにもエラーの文にも出ず_入力の文字はエスケープして出す() {
    Page page =
        clerk.post(
            PHONE,
            entry(openKey(), "orderer.name", "<script>alert(1)</script>", "deliveryDate", "x"));

    assertThat(page.status()).isEqualTo(422);
    assertThat(page.body()).doesNotContain("<script>alert(1)").contains("&lt;script&gt;");
  }

  @Test
  void 印のない送信は断る() {
    Page page = clerk.postRaw(PHONE, HttpBrowser.form(entry(openKey())));

    assertThat(page.status()).isEqualTo(403);
    assertThat(countOf("ordering.customer_order")).isZero();
  }
}
