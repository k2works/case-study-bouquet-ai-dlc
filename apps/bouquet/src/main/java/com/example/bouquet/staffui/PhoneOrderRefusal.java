package com.example.bouquet.staffui;

import com.example.bouquet.ordering.application.Quote;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.ModelAndView;

/**
 * 受け付けを断ったときの S7 の確認の画面（BR39.5）。どれも 409
 * で、「受け付けは完了していません」と理由を示す。受け付けは画面を入れ替える送り方なので、確認の画面の答えの画面の印が付く。 花束を選び直してもらう断りは、入力の画面で示すので、ここにはない。
 */
final class PhoneOrderRefusal {

  /** 「届け日を選び直す」だけを置く。 */
  static final String CHOOSE_DATE = "chooseDate";

  private PhoneOrderRefusal() {}

  /** 価格か構成が変わった。前と今を示し、今の内容でもう一度受け付けられる確認の画面にする。 */
  static ModelAndView quoteChanged(PhoneOrderForm form, Quote before, Quote current) {
    return refused(form, current, "確認している間に、花束の内容が変わりました")
        .addObject("changes", changes(before, current))
        .addObject("nextStep", "新しい内容を確かめて、もう一度受け付けてください");
  }

  /** 届け日が範囲の外になった。 */
  static ModelAndView deliveryDateOutOfRange(PhoneOrderForm form, Quote quote) {
    return refused(form, quote, PhoneOrderScreen.CHOOSE_DATE_AGAIN)
        .addObject("actions", CHOOSE_DATE);
  }

  private static ModelAndView refused(PhoneOrderForm form, Quote quote, String reason) {
    ModelAndView screen = PhoneOrderScreen.confirmation(form, quote);
    screen.setStatus(HttpStatus.CONFLICT);
    return screen.addObject("refusal", reason);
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
