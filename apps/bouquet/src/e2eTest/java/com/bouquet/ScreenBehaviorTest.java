package com.bouquet;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.shared.Role;
import com.microsoft.playwright.Page;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 画面の JavaScript の動き（保存中のボタン、花束の行の増減）を確かめます。 */
@Tag("u1")
class ScreenBehaviorTest extends BrowserTest {

  @Test
  void 保存の途中は_ボタンの文字が変わり_もう一度押せない() {
    Page page = open(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.PURCHASER));
    page.navigate("/staff/items/new");
    page.getByTestId("name").fill("赤バラ");
    page.getByTestId("shelfLifeDays").fill("5");
    page.getByTestId("purchaseUnit").fill("10");
    page.getByTestId("leadTimeDays").fill("2");
    page.getByTestId("supplierName").fill("A 生花");
    // 送信のすぐ後の画面は次の画面に替わってしまうので、送信した時のボタンのようすを控えておきます
    page.evaluate(
        """
        document.addEventListener("submit", () => {
          const button = document.querySelector("[data-testid=save]");
          sessionStorage.setItem("button", `${button.textContent} ${button.disabled}`);
        })
        """);

    page.getByTestId("save").dblclick();

    assertThat(page.getByTestId("item")).hasCount(1);
    assertThat(page.evaluate("sessionStorage.getItem('button')")).isEqualTo("保存しています… true");
    assertThat(countOf("catalog.item")).isEqualTo(1);
  }

  @Test
  void 花束の行を外すと_前の行へ移り_行の番号が付け直される() {
    shop.item("赤バラ");
    Page page = open(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.FLORIST));
    page.navigate("/staff/bouquets/new");
    page.getByTestId("name").fill("記念日のバラ");
    page.getByTestId("add-row").click();
    page.getByTestId("add-row").click();
    page.getByTestId("quantity").nth(2).fill("7");
    assertThat(page.getByLabel("3 行目の数量")).hasValue("7");

    page.getByLabel("2 行目を外す").click();

    assertThat(page.getByTestId("row")).hasCount(2);
    assertThat(page.getByLabel("1 行目の単品")).isFocused();
    assertThat(page.getByLabel("2 行目の数量")).hasValue("7");
    // 画面を移らずに変える
    assertPath(page, "/staff/bouquets/new");
    assertThat(page.getByTestId("name")).hasValue("記念日のバラ");
  }

  @ParameterizedTest(name = "JavaScript が動く：{0}")
  @ValueSource(booleans = {true, false})
  void 入力欄で_Enter_を押すと_行は外れずに保存が動く(boolean javaScript) {
    shop.item("赤バラ");
    Page page = open(DESKTOP_WIDTH, javaScript, testAccounts.loggedInStaff(Role.FLORIST));
    page.navigate("/staff/bouquets/new");
    page.getByTestId("name").fill("記念日のバラ");
    page.getByTestId("price").fill("5000");

    page.getByTestId("price").press("Enter");

    assertThat(page.getByTestId("alert")).hasText("1 か所を直してください。");
    assertThat(page.getByTestId("row")).hasCount(1);
    assertThat(page.getByTestId("name")).hasValue("記念日のバラ");
    // JavaScript が動かないときだけ、入力欄の前にも保存のボタンが見える
    assertThat(page.getByTestId("save-first")).hasCount(javaScript ? 0 : 1);
  }
}
