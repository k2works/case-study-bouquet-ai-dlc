package com.bouquet;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.screen.Credentials;
import com.bouquet.shared.Role;
import com.microsoft.playwright.Page;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * 主な流れを、初めから終わりまで通します。スタッフが単品と花束を登録し、得意先が会員登録をして注文し、スタッフが受注一覧で見ます。
 *
 * <p>AC5.1.1、AC1.1.1、AC1.3.1、AC2.1.1、AC2.1.2、AC2.2.1、AC2.2.6、AC2.4.6、AC2.5.1、AC3.1.1 を確かめます。
 */
@Tag("u1")
class MainFlowTest extends BrowserTest {

  @Test
  void マウスで通す() {
    run(open(DESKTOP_WIDTH), open(PHONE_WIDTH), Hands.Mouse::new);
  }

  @Test
  void キーボードだけで通す() {
    run(open(DESKTOP_WIDTH), open(PHONE_WIDTH), Hands.Keyboard::new);
  }

  @Test
  void JavaScript_を止めて通す() {
    run(open(DESKTOP_WIDTH, false), open(PHONE_WIDTH, false), Hands.Mouse::new);
  }

  private void run(Page staff, Page customer, Function<Page, Hands> handsOf) {
    List<String> consoleErrors = new ArrayList<>();
    for (Page page : List.of(staff, customer)) {
      page.onConsoleMessage(message -> {
        if ("error".equals(message.type())) {
          consoleErrors.add(message.text());
        }
      });
    }
    Hands staffHands = handsOf.apply(staff);
    Hands customerHands = handsOf.apply(customer);

    loginStaff(staff, staffHands);
    registerItems(staff, staffHands);
    registerBouquet(staff, staffHands);
    registerCustomer(customer, customerHands);
    placeOrder(customer, customerHands);
    seeOrder(staff, staffHands);

    // 止められた部品（CSP）や、動かなかった JavaScript がないこと
    assertThat(consoleErrors).isEmpty();
  }

  private void loginStaff(Page page, Hands hands) {
    Credentials credentials = testAccounts.staff("zenbu@example.com", Role.values());
    page.navigate("/staff/login");
    hands.enter("email", credentials.email());
    hands.enter("password", credentials.password());
    hands.use("login");
    assertPath(page, "/staff/orders");
    assertThat(page.getByTestId("operator-name")).hasText("例 花子 さん");
    assertThat(main(page)).containsText("受注はまだありません。");
  }

  private static void registerItems(Page page, Hands hands) {
    hands.use("menu-S-04");
    assertThat(main(page)).containsText("単品はまだありません。最初の単品を登録してください。");
    registerItem(hands, "R 赤バラ", "5", "10", "2", "A 生花");
    assertThat(page.getByTestId("registered")).hasText("R 赤バラを登録しました。");
    registerItem(hands, "K カスミソウ", "7", "20", "3", "B 園芸");
    assertThat(page.getByTestId("registered")).hasText("K カスミソウを登録しました。");
    assertThat(page.getByTestId("item").first().locator("td"))
        .hasText(new String[] {"R 赤バラ", "5 日", "10 本", "2 日", "A 生花", "直す"});
  }

  private static void registerItem(
      Hands hands, String name, String days, String unit, String leadTime, String supplier) {
    hands.use("new-item");
    hands.enter("name", name);
    hands.enter("shelfLifeDays", days);
    hands.enter("purchaseUnit", unit);
    hands.enter("leadTimeDays", leadTime);
    hands.enter("supplierName", supplier);
    hands.use("save");
  }

  private static void registerBouquet(Page page, Hands hands) {
    hands.use("menu-S-05");
    assertThat(main(page)).containsText("花束はまだありません。");
    hands.use("new-bouquet");
    hands.enter("name", "記念日のバラ");
    hands.enter("price", "5000");
    if (page.getByTestId("show-items").isVisible()) {
      // JavaScript が動かないときは、先に一覧を出す
      hands.use("show-items");
    }
    hands.choose("item", "R 赤バラ");
    hands.enter("quantity", "10");
    hands.use("add-row");
    // キーボードの位置は、足した行の単品へ移る
    assertThat(page.getByTestId("item").last()).isFocused();
    assertThat(page.getByTestId("row")).hasCount(2);
    hands.choose("item", "K カスミソウ");
    hands.enter("quantity", "3");
    hands.use("save");
    assertThat(page.getByTestId("registered")).hasText("記念日のバラを登録しました。");
    assertThat(page.getByTestId("bouquet")).containsText("R 赤バラ 10、K カスミソウ 3");
  }

  private static void registerCustomer(Page page, Hands hands) {
    page.navigate("/");
    assertThat(page.getByTestId("bouquet")).hasCount(1);
    assertThat(page.getByTestId("bouquet")).containsText("記念日のバラ");
    assertThat(page.getByTestId("bouquet")).containsText("5,000 円（税込み）");
    hands.use("order");
    assertThat(main(page)).containsText("「記念日のバラ」の注文に進むには、ログインしてください。");
    hands.use("register-link");
    hands.enter("name", "例 太郎");
    hands.enter("email", "taro@example.com");
    hands.enter("phone", "000-0000-0001");
    hands.enter("password", "rei-no-aikotoba");
    hands.use("register");
    assertThat(page.getByTestId("customer-name")).hasText("例 太郎 さん");
  }

  private static void placeOrder(Page page, Hands hands) {
    assertPath(page, "/orders/new?bouquetId=1");
    assertThat(page.getByTestId("payment")).containsText("事前に登録したクレジットカード");
    hands.enterDate("deliveryDate", 2026, 12, 25);
    hands.enter("recipientName", "例 次郎");
    hands.enter("recipientAddress", "東京都例区例町 1-2-3");
    hands.enter("recipientPhone", "000-0000-0002");
    hands.enter("message", "お誕生日おめでとう");
    hands.use("to-confirm");
    assertThat(main(page)).containsText("まだ注文は終わっていません");
    assertThat(page.getByTestId("delivery-date")).hasText("2026 年 12 月 25 日（金）");
    assertThat(page.getByTestId("payment")).isVisible();
    hands.use("place-order");
    assertPath(page, "/orders/00001");
    assertThat(page.getByTestId("order-number")).hasText("00001");
    assertThat(page.getByTestId("bouquet")).hasText("記念日のバラ　5,000 円（税込み）");
    assertThat(page.getByTestId("delivery-date")).hasText("2026 年 12 月 25 日（金）");
    assertThat(main(page)).containsText("例 次郎東京都例区例町 1-2-3000-0000-0002");
    assertThat(page.getByTestId("message")).hasText("お誕生日おめでとう");
  }

  private static void seeOrder(Page page, Hands hands) {
    hands.use("menu-S-03");
    assertThat(page.getByTestId("order")).hasCount(1);
    assertThat(page.getByTestId("order").locator("td"))
        .hasText(
            new String[] {
              "00001", "例 太郎", "記念日のバラ", "例 次郎", "2026/12/24（木）", "2026/12/25（金）", "受注済"
            });
  }
}
