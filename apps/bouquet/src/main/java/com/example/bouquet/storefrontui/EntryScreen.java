package com.example.bouquet.storefrontui;

import com.example.bouquet.ordering.application.DeliveryRange;
import com.example.bouquet.ordering.application.FieldRule;
import com.example.bouquet.ordering.application.InputRuleSet;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.shared.FieldError;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.ModelAndView;

/**
 * C2 注文の入力の組み立て。確認、確定、戻る操作の受け付けが使う。欄に、Ordering
 * の決まりと誤りの文を属性として書き出す（BR28.1）。誤りは、先頭の一覧と欄の下に同じ文で示す（BR28.2）。
 */
@Component
class EntryScreen {

  /** 確定や戻る操作で、届け日が範囲の外になったときの文（BR24.5、BR24.6、BR25.1）。 */
  static final String CHOOSE_DATE_AGAIN = "届け日を選び直してください";

  private static final String DELIVERY_DATE = "deliveryDate";

  private final Map<String, ScreenRule> rules;

  EntryScreen(Ordering ordering) {
    InputRuleSet set = ordering.getInputRules();
    Map<String, ScreenRule> byId = new LinkedHashMap<>();
    for (FieldRule rule : set.fields()) {
      EntryField field = EntryField.of(rule.field());
      byId.put(field.id(), ScreenRule.of(rule, set.phone(), field));
    }
    this.rules = Map.copyOf(byId);
  }

  /** 誤りのない C2。 */
  ModelAndView of(OrderForm form, Shown bouquet, DeliveryRange range) {
    return new ModelAndView("storefrontui/order-entry")
        .addObject("form", form)
        .addObject("bouquet", bouquet)
        .addObject("errors", Map.of())
        .addObject("errorKinds", Map.of())
        .addObject("rules", rules)
        .addObject("focusDeliveryDate", false)
        .addObject("deliveryDates", DeliveryDates.choices(range))
        .addObject("deliveryPeriod", DeliveryDates.period(range));
  }

  /** 誤りを示した C2。誤りは、CT4 の欄の順に届く。 */
  ModelAndView withErrors(
      OrderForm form, Shown bouquet, DeliveryRange range, List<FieldError> errors) {
    return shown(form, bouquet, range, errors, new LinkedHashMap<>(), new LinkedHashMap<>());
  }

  /**
   * 確定と戻る操作で返す C2。選んであった届け日が、いまの範囲の外なら（0 時をまたいだときなど）、選び直してもらう。範囲は、その操作で 1
   * 回読んだ時刻で決める（BR24.6、BR25.1、RD39）。
   */
  ModelAndView returning(
      OrderForm form, Shown bouquet, DeliveryRange range, List<FieldError> errors) {
    String date = form.order().deliveryDate();
    return date.isEmpty() || DeliveryDates.isChoosable(range, date)
        ? withErrors(form, bouquet, range, errors)
        : withDateToChooseAgain(form, bouquet, range, errors);
  }

  /** 届け日を選ばれていない状態にし、「届け日を選び直してください」を、一覧の最初と届け日の欄の下に示した C2。ほかの誤りは、そのあとに続ける（BR24.6、BR25.1）。 */
  private ModelAndView withDateToChooseAgain(
      OrderForm form, Shown bouquet, DeliveryRange range, List<FieldError> others) {
    Map<String, String> messages = new LinkedHashMap<>();
    Map<String, String> kinds = new LinkedHashMap<>();
    messages.put(DELIVERY_DATE, CHOOSE_DATE_AGAIN);
    kinds.put(DELIVERY_DATE, kindName(FieldError.Kind.OUT_OF_RANGE));
    return shown(form.withoutDeliveryDate(), bouquet, range, others, messages, kinds);
  }

  /** 操作の場所を、誤りの一覧ではなく届け日の欄に移す C2 にする（「届け日を選び直す」で開いたとき。BR25.1、RD37）。画面の中の印は 1 つだけになる。 */
  static ModelAndView focusingDeliveryDate(ModelAndView screen) {
    return screen.addObject("focusDeliveryDate", true);
  }

  private ModelAndView shown(
      OrderForm form,
      Shown bouquet,
      DeliveryRange range,
      List<FieldError> errors,
      Map<String, String> messages,
      Map<String, String> kinds) {
    for (FieldError error : errors) {
      String id = EntryField.of(error.field()).id();
      messages.put(id, message(error, range));
      kinds.put(id, kindName(error.kind()));
    }
    return of(form, bouquet, range).addObject("errors", messages).addObject("errorKinds", kinds);
  }

  private static String message(FieldError error, DeliveryRange range) {
    EntryField field = EntryField.of(error.field());
    return switch (error.kind()) {
      case REQUIRED -> field.required();
      case TOO_LONG -> field.tooLong();
      case BAD_FORMAT -> field.badFormat();
      case OUT_OF_RANGE -> "届け日は、" + DeliveryDates.period(range) + "を選んでください";
      default -> throw new IllegalArgumentException("注文の欄にない誤りの種類");
    };
  }

  /** CT4 の種類の名前（TOO_LONG なら tooLong）。画面の確かめも同じ名前を使う（SD24）。 */
  static String kindName(FieldError.Kind kind) {
    String[] words = kind.name().toLowerCase(Locale.ROOT).split("_");
    StringBuilder name = new StringBuilder(words[0]);
    for (int i = 1; i < words.length; i++) {
      name.append(Character.toUpperCase(words[i].charAt(0))).append(words[i].substring(1));
    }
    return name.toString();
  }

  /**
   * C2 に示す花束の名前と価格。花束を読めないときは null にして示さない。
   *
   * @param name 花束の名前
   * @param price 税込みの価格
   */
  record Shown(String name, int price) {}
}
