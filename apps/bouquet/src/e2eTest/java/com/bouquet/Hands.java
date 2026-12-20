package com.bouquet;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

/** 画面の操作のしかたです。同じ流れを、マウスとキーボードの両方で通すために分けています。部品は data-testid で指します。 */
interface Hands {

  /** ボタンやリンクを使います。 */
  void use(String testId);

  /** 入力欄に入れます。 */
  void enter(String testId, String text);

  /** 日付の欄に入れます。 */
  void enterDate(String testId, int year, int month, int day);

  /** 選ぶ欄から選びます。選ぶ行の名前は、ほかの行と違う英数字で始めます。 */
  void choose(String testId, String label);

  /** マウスで使い、文字はまとめて入れます。同じ目印が並ぶときは、最後のものを使います。 */
  record Mouse(Page page) implements Hands {

    @Override
    public void use(String testId) {
      page.getByTestId(testId).last().click();
    }

    @Override
    public void enter(String testId, String text) {
      page.getByTestId(testId).last().fill(text);
    }

    @Override
    public void enterDate(String testId, int year, int month, int day) {
      enter(testId, "%04d-%02d-%02d".formatted(year, month, day));
    }

    @Override
    public void choose(String testId, String label) {
      Locator target = page.getByTestId(testId).last();
      // 人が欄を押したときと同じように、先に欄へ移る。selectOption だけでは、欄へ移らずに値が変わる
      target.focus();
      target.selectOption(new com.microsoft.playwright.options.SelectOption().setLabel(label));
    }
  }

  /** キーボードだけで使います。Tab で移り、Enter で動かします。 */
  record Keyboard(Page page) implements Hands {

    private static final int TAB_LIMIT = 60;

    @Override
    public void use(String testId) {
      tabTo(testId);
      page.keyboard().press("Enter");
    }

    @Override
    public void enter(String testId, String text) {
      tabTo(testId);
      page.keyboard().insertText(text);
      assertThat(page.getByTestId(testId).last()).hasValue(text);
    }

    @Override
    public void enterDate(String testId, int year, int month, int day) {
      tabTo(testId);
      String monthAndDay = "%02d%02d".formatted(month, day);
      // 欄の並びは OS の言語で変わります。先に月、日、年の順で入れ、違えば初めに戻って年から入れます
      page.keyboard().type(monthAndDay + year);
      Locator target = page.getByTestId(testId).last();
      if (!"%04d-%02d-%02d".formatted(year, month, day).equals(target.inputValue())) {
        page.keyboard().press("ArrowLeft");
        page.keyboard().press("ArrowLeft");
        page.keyboard().type(String.valueOf(year));
        page.keyboard().press("ArrowRight");
        page.keyboard().type(monthAndDay);
      }
      assertThat(target).hasValue("%04d-%02d-%02d".formatted(year, month, day));
    }

    @Override
    public void choose(String testId, String label) {
      tabTo(testId);
      Locator target = page.getByTestId(testId).last();
      // 初めの 1 文字を打つと、その文字で始まる行が選ばれます。矢印の動きは OS で違うので使いません
      page.keyboard().press(label.substring(0, 1));
      assertThat(target.locator("option:checked")).hasText(label);
    }

    private void tabTo(String testId) {
      Locator target = page.getByTestId(testId).last();
      assertThat(target).isVisible();
      for (int i = 0; i < TAB_LIMIT; i++) {
        if (isFocused(target)) {
          return;
        }
        page.keyboard().press("Tab");
      }
      throw new AssertionError("キーボードで移れません：" + testId);
    }

    private static boolean isFocused(Locator target) {
      return (Boolean) target.evaluate("element => element === document.activeElement");
    }
  }
}
