package com.example.bouquet.storefrontui;

import com.example.bouquet.ordering.application.Quote;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.ModelAndView;

/**
 * 確定を断ったときの C3（BR24.3 から BR24.5）。どれも 409 で、「注文は完了していません」と理由を示す。確定は画面を入れ替える送り方なので、C3
 * の答えの画面の印が付く（RD35）。
 */
final class RefusalScreen {

  /** 「この内容で注文する」と「入力に戻って直す」を置く。 */
  static final String PLACE = "place";

  /** 「届け日を選び直す」だけを置く。 */
  static final String CHOOSE_DATE = "chooseDate";

  /** C1 へ進む操作だけを置く。 */
  static final String BOUQUETS = "bouquets";

  private RefusalScreen() {}

  /** 価格か構成が変わった。前と今を示し、今の内容でもう一度確定できる C3 にする（BR24.3）。 */
  static ModelAndView quoteChanged(OrderForm form, Quote before, Quote current) {
    return refused(form, current, "確認している間に、花束の内容が変わりました", PLACE)
        .addObject("changes", changes(before, current))
        .addObject("nextStep", "新しい内容を確かめて、もう一度注文してください");
  }

  /** 花束が「出さない」になったか、消された（BR24.4）。 */
  static ModelAndView notOrderable(OrderForm form, Quote quote) {
    return refused(form, quote, OrderEntryController.NOT_ORDERABLE, BOUQUETS);
  }

  /** 届け日が範囲の外になった（BR24.5）。 */
  static ModelAndView deliveryDateOutOfRange(OrderForm form, Quote quote) {
    return refused(form, quote, EntryScreen.CHOOSE_DATE_AGAIN, CHOOSE_DATE);
  }

  private static ModelAndView refused(OrderForm form, Quote quote, String reason, String actions) {
    ModelAndView screen = ConfirmationScreen.of(form, quote);
    screen.setStatus(HttpStatus.CONFLICT);
    return screen.addObject("refusal", reason).addObject("actions", actions);
  }

  /** 変わった方だけを、「価格：5,500 円 から 6,000 円」の形で並べる。名前だけの違いは示さない。 */
  private static List<String> changes(Quote before, Quote current) {
    List<String> changes = new ArrayList<>();
    if (before.price() != current.price()) {
      changes.add("価格：" + yen(before.price()) + " から " + yen(current.price()));
    }
    if (!recipe(before).equals(recipe(current))) {
      changes.add("構成：" + materials(before) + " から " + materials(current));
    }
    return changes;
  }

  private static List<String> recipe(Quote quote) {
    return quote.materials().stream()
        .map(material -> material.materialId() + ":" + material.quantity())
        .toList();
  }

  private static String materials(Quote quote) {
    return quote.materials().stream()
        .map(material -> material.materialName() + " " + material.quantity() + " 本")
        .collect(Collectors.joining("、"));
  }

  private static String yen(int price) {
    return String.format("%,d 円", price);
  }
}
