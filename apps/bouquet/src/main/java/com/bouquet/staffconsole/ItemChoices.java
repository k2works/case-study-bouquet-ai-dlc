package com.bouquet.staffconsole;

import com.bouquet.catalog.screen.ItemView;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 花束の登録の画面で選べる単品です。
 *
 * <p>保存に失敗した直後はデータベースを読まずに画面を出すので、選べる単品も、画面の隠れた欄に入れて往復させます（NFR8.5）。見せるためだけに使い、単品があるかは保存のときに確かめます。
 */
public record ItemChoices(List<Choice> choices) {

  public ItemChoices {
    choices = List.copyOf(choices);
  }

  /** 名前の文字の番号の順に並べます。データベースの設定によらず、いつも同じ並びになります。 */
  static ItemChoices of(List<ItemView> items) {
    return new ItemChoices(
        items.stream()
            .sorted(Comparator.comparing(ItemView::name))
            .map(item -> new Choice(String.valueOf(item.itemId()), item.name()))
            .toList());
  }

  /** 隠れた欄の文字から読み取ります。 */
  static ItemChoices parse(String text) {
    return new ItemChoices(
        text.lines()
            .map(line -> line.split(" ", 2))
            .filter(parts -> parts.length == 2)
            .map(parts -> new Choice(parts[0], parts[1]))
            .toList());
  }

  /** 隠れた欄に入れる文字です。1 行に 1 つ、番号と名前を並べます。 */
  public String hiddenText() {
    return choices.stream()
        .map(choice -> choice.itemId() + " " + choice.name())
        .collect(Collectors.joining("\n"));
  }

  /** 選べる単品 1 つです。 */
  public record Choice(String itemId, String name) {}
}
