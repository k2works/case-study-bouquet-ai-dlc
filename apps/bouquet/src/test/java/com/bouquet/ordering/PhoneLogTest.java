package com.bouquet.ordering;

import static com.bouquet.ordering.PhoneScenes.entry;
import static com.bouquet.ordering.PhoneScenes.order;
import static com.bouquet.ordering.PhoneScenes.value;
import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.ordering.screen.OrderingScreen;
import com.bouquet.ordering.screen.PhoneOrderEntry;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestShop;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** 電話注文のログを確かめます（NFR10.29〜NFR10.31、NFR6.23）。 */
@Tag("u8")
@ExtendWith(OutputCaptureExtension.class)
class PhoneLogTest extends DatabaseTest {

  @Autowired private OrderingScreen ordering;
  @Autowired private TestAccounts accounts;
  @Autowired private TestShop shop;

  private SessionToken clerk;
  private SessionToken taro;
  private long bouquetId;

  @BeforeEach
  void ログインし_花束を用意する() {
    clerk = accounts.loggedInStaff(Role.ORDER_CLERK);
    taro = accounts.loggedInCustomer("例 太郎", "taro@example.com");
    bouquetId = shop.bouquet("ひみつの春の花束", 5000);
  }

  @Test
  void 登録と再送は_受付方法とスタッフの番号つきで_1_行ずつ残り_個人情報は出ない(CapturedOutput output) {
    String key = value(ordering.issuePhoneSubmissionKey(clerk)).value();
    PhoneOrderEntry entry = entry(bouquetId, "2026-12-25");

    ordering.placePhoneOrder(clerk, key, entry);
    ordering.placePhoneOrder(clerk, key, entry);

    assertThat(changeLines(output))
        .containsExactly(
            "kind=change operation=ordering.order.placed target=order:1 channel=PHONE"
                + " operator=STAFF:1",
            "kind=change operation=ordering.order.replayed target=order:1 channel=PHONE");
    assertThat(output)
        .doesNotContain("例 電話子", "000-0000-0101", "例 花子", "000-0000-0002", "東京都例区", "ひみつ", key);
  }

  @Test
  void 断りは_操作の名前と理由の名前だけが残り_故障にも変更にも数えない(CapturedOutput output) {
    String key = value(ordering.issuePhoneSubmissionKey(clerk)).value();
    jdbc.update("update catalog.bouquet set sale_status = 'STOPPED'");

    ordering.placePhoneOrder(clerk, key, new PhoneOrderEntry("", "", order(bouquetId, "x")));
    ordering.placePhoneOrder(clerk, key, entry(bouquetId, "2026-12-25"));
    ordering.placePhoneOrder(clerk, "発行していない番号", entry(bouquetId, "2026-12-25"));
    ordering.placePhoneOrder(taro, key, entry(bouquetId, "2026-12-25"));

    assertThat(refusalLines(output))
        .containsExactly(
            "kind=refusal operation=ordering.placePhoneOrder reason=INVALID_INPUT"
                + " fields=[orderer.name:EMPTY,orderer.phone:EMPTY,deliveryDate:FORMAT]",
            "kind=refusal operation=ordering.placePhoneOrder reason=BOUQUET_STOPPED fields=[]",
            "kind=refusal operation=ordering.placePhoneOrder reason=INVALID_INPUT"
                + " fields=[submissionKey:FORMAT]",
            "kind=refusal operation=ordering.placePhoneOrder reason=STAFF_ONLY fields=[]");
    assertThat(output).doesNotContain("kind=fault");
    assertThat(changeLines(output)).isEmpty();
    assertThat(output).doesNotContain("例 電話子", "000-0000-0101", "ひみつ", key);
  }

  @Test
  void WEB_の確定のログは_今までの形のまま(CapturedOutput output) {
    String key = value(ordering.issueSubmissionKey(taro)).value();
    var web = order(bouquetId, "2026-12-25");

    ordering.placeWebOrder(taro, key, web);
    ordering.placeWebOrder(taro, key, web);

    assertThat(changeLines(output))
        .containsExactly(
            "kind=change operation=ordering.order.placed target=order:1 channel=WEB"
                + " operator=CUSTOMER:1",
            "kind=change operation=ordering.order.replayed target=order:1");
  }

  private static List<String> changeLines(CapturedOutput output) {
    return linesWith(output, "kind=change");
  }

  private static List<String> refusalLines(CapturedOutput output) {
    return linesWith(output, "kind=refusal");
  }

  private static List<String> linesWith(CapturedOutput output, String kind) {
    return output
        .getAll()
        .lines()
        .filter(line -> line.contains(kind))
        .map(line -> line.substring(line.indexOf(kind)))
        .toList();
  }
}
