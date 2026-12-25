package com.example.bouquet.staffui;

import com.example.bouquet.ordering.application.DeliveryRange;
import com.example.bouquet.ordering.application.FieldRule;
import com.example.bouquet.ordering.application.InputRuleSet;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.ordering.application.PhoneRule;
import com.example.bouquet.ordering.application.Quote;
import com.example.bouquet.productcatalog.application.ListedBouquetView;
import com.example.bouquet.shared.FieldError;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.ModelAndView;

/**
 * S7 電話の注文の入力と確認の画面の組み立て（W46、W47）。欄に、Ordering の決まりと誤りの文を属性として書き出す（BR38.1、BR38.5）。決まりは作るときに 1
 * 回だけ読む（PD32）。誤りは、先頭の一覧と欄の下に同じ文で、画面の上からの順に示す（BR38.3）。
 */
@Component
class PhoneOrderScreen {

  /** 花束を選んでいないときの文（BR38.2）。 */
  static final String CHOOSE_BOUQUET = "花束を選んでください";

  /** 選んだ花束が「出さない」になったか消されたときの文（BR38.2）。 */
  static final String CHOOSE_ANOTHER_BOUQUET = "この花束は、いま注文できません。別の花束を選んでください";

  /** 受け付けのときに、届け日が範囲の外になったときの文（BR39.5）。 */
  static final String CHOOSE_DATE_AGAIN = "届け日を選び直してください";

  private static final String BOUQUET = "bouquetId";
  private static final String DELIVERY_DATE = "deliveryDate";
  private static final String NOT_ORDERABLE = "notOrderable";
  private static final String PHONE = "phone";

  private final Map<String, Rule> rules;

  PhoneOrderScreen(Ordering ordering) {
    InputRuleSet set = ordering.getInputRules();
    Map<String, Rule> byId = new LinkedHashMap<>();
    for (FieldRule rule : set.fields()) {
      PhoneOrderField field = PhoneOrderField.of(rule.field());
      byId.put(field.id(), Rule.of(rule, set.phone(), field));
    }
    this.rules = Map.copyOf(byId);
  }

  /** 誤りのない入力の画面。 */
  ModelAndView entry(PhoneOrderForm form, List<ListedBouquetView> bouquets, DeliveryRange range) {
    return new ModelAndView("staffui/phone-order-entry")
        .addObject("form", form)
        .addObject("bouquets", choices(bouquets, form.order().bouquetId()))
        .addObject("errors", Map.of())
        .addObject("errorKinds", Map.of())
        .addObject("rules", rules)
        .addObject("focusDeliveryDate", false)
        .addObject("deliveryDates", dates(range))
        .addObject("deliveryPeriod", DateTexts.period(range));
  }

  /** 誤りを示した入力の画面。花束を選んでいないときは、「花束を選んでください」を一覧の最初に置く（BR38.2）。ほかの誤りは、CT4 の欄の順に届く。 */
  ModelAndView withErrors(
      PhoneOrderForm form,
      List<ListedBouquetView> bouquets,
      DeliveryRange range,
      List<FieldError> errors) {
    Shown shown = new Shown();
    if (!form.hasBouquet()) {
      shown.put(BOUQUET, CHOOSE_BOUQUET, kindName(FieldError.Kind.REQUIRED));
      return shown(form.withoutBouquet(), bouquets, range, errors, shown);
    }
    return shown(form, bouquets, range, errors, shown);
  }

  /** 選んだ花束を、いま注文できない入力の画面。花束を選ばれていない状態にし、ほかの入力を残す（BR38.2）。 */
  ModelAndView withBouquetToChooseAgain(
      PhoneOrderForm form, List<ListedBouquetView> bouquets, DeliveryRange range) {
    Shown shown = new Shown();
    shown.put(BOUQUET, CHOOSE_ANOTHER_BOUQUET, NOT_ORDERABLE);
    return shown(form.withoutBouquet(), bouquets, range, List.of(), shown);
  }

  /** 戻る操作と受け付けで返す入力の画面。選んであった届け日が、いまの範囲の外なら、選び直してもらう。範囲は、その操作で 1 回読んだ時刻で決める（BR39.5）。 */
  ModelAndView returning(
      PhoneOrderForm form,
      List<ListedBouquetView> bouquets,
      DeliveryRange range,
      List<FieldError> errors) {
    String date = form.order().deliveryDate();
    if (date.isEmpty() || isChoosable(range, date)) {
      return withErrors(form, bouquets, range, errors);
    }
    Shown shown = new Shown();
    shown.put(DELIVERY_DATE, CHOOSE_DATE_AGAIN, kindName(FieldError.Kind.OUT_OF_RANGE));
    return shown(form.withoutDeliveryDate(), bouquets, range, errors, shown);
  }

  /** 操作の場所を、誤りの一覧ではなく届け日の欄に移す入力の画面にする（「届け日を選び直す」で開いたとき。BR38.3）。 */
  static ModelAndView focusingDeliveryDate(ModelAndView screen) {
    return screen.addObject("focusDeliveryDate", true);
  }

  /** 確認の画面。届いた値だけで作れるので、保存先が故障していても示せる（BR39.1）。 */
  static ModelAndView confirmation(PhoneOrderForm form, Quote quote) {
    return new ModelAndView("staffui/phone-order-confirmation")
        .addObject("form", form)
        .addObject("quote", quote)
        .addObject("deliveryDate", dateLabel(form.order().deliveryDate()));
  }

  private ModelAndView shown(
      PhoneOrderForm form,
      List<ListedBouquetView> bouquets,
      DeliveryRange range,
      List<FieldError> errors,
      Shown shown) {
    for (FieldError error : errors) {
      String id = PhoneOrderField.of(error.field()).id();
      shown.put(id, message(error, range), kindName(error.kind()));
    }
    return entry(form, bouquets, range)
        .addObject("errors", shown.messages)
        .addObject("errorKinds", shown.kinds);
  }

  private static String message(FieldError error, DeliveryRange range) {
    PhoneOrderField field = PhoneOrderField.of(error.field());
    return switch (error.kind()) {
      case REQUIRED -> field.required();
      case TOO_LONG -> field.tooLong();
      case BAD_FORMAT -> field.badFormat();
      case OUT_OF_RANGE -> "届け日は、" + DateTexts.period(range) + "を選んでください";
      default -> throw new IllegalArgumentException("注文の欄にない誤りの種類");
    };
  }

  /** CT4 の種類の名前（TOO_LONG なら tooLong）。画面の確かめも同じ名前を使う（BR38.5）。 */
  static String kindName(FieldError.Kind kind) {
    String[] words = kind.name().toLowerCase(Locale.ROOT).split("_");
    StringBuilder name = new StringBuilder(words[0]);
    for (int i = 1; i < words.length; i++) {
      name.append(Character.toUpperCase(words[i].charAt(0))).append(words[i].substring(1));
    }
    return name.toString();
  }

  private static List<Choice> choices(List<ListedBouquetView> bouquets, String chosen) {
    return bouquets.stream()
        .map(bouquet ->
            new Choice(
                bouquet.bouquetId(),
                String.format("%s（税込 %,d 円）", bouquet.name(), bouquet.price()),
                bouquet.bouquetId().equals(chosen)))
        .toList();
  }

  private static List<Choice> dates(DeliveryRange range) {
    return range
        .firstDate()
        .datesUntil(range.lastDate().plusDays(1))
        .map(date -> new Choice(date.toString(), DateTexts.dateWithDay(date), false))
        .toList();
  }

  private static boolean isChoosable(DeliveryRange range, String text) {
    try {
      LocalDate date = LocalDate.parse(text);
      return !date.isBefore(range.firstDate()) && !date.isAfter(range.lastDate());
    } catch (DateTimeParseException unreadable) {
      return false;
    }
  }

  private static String dateLabel(String text) {
    try {
      return DateTexts.dateWithDay(LocalDate.parse(text.strip()));
    } catch (DateTimeParseException unreadable) {
      return "";
    }
  }

  /** 示す誤りの文と種類。欄の id の順に並べる。 */
  private static final class Shown {
    private final Map<String, String> messages = new LinkedHashMap<>();
    private final Map<String, String> kinds = new LinkedHashMap<>();

    void put(String id, String message, String kind) {
      messages.put(id, message);
      kinds.put(id, kind);
    }
  }

  /**
   * 選ぶ欄の 1 つの項目。
   *
   * @param value 送る値
   * @param label 示す文字
   * @param selected 選ばれているか
   */
  record Choice(String value, String label, boolean selected) {}

  /**
   * 1 つの欄に書き出す、決まりと誤りの文の属性（BR38.1）。値はどれも、Ordering の決まりと {@link PhoneOrderField} の文から作り、入力の値を含まない。
   * 属性を付けないものは null にする。
   *
   * @param required 必須か（data-rule-required）
   * @param maxLength 見た目の文字数の上限（data-rule-max-length）
   * @param maxCodePoints 符号の数の上限（data-rule-max-code-points）
   * @param format 形の名前（data-rule-format）
   * @param multiline LF を受け付けるか（data-rule-multiline）
   * @param digits 電話番号の数字の数。空白で区切る（data-rule-digits）
   * @param messageRequired 空のときの文（data-message-required）
   * @param messageTooLong 長すぎるときの文（data-message-too-long）
   * @param messageBadFormat 形が違うときの文（data-message-bad-format）
   */
  record Rule(
      String required,
      String maxLength,
      String maxCodePoints,
      String format,
      String multiline,
      String digits,
      String messageRequired,
      String messageTooLong,
      String messageBadFormat) {

    /** Ordering の決まりと、欄の文から作る。文は、その種類の誤りが起こりうる欄にだけ付ける。 */
    static Rule of(FieldRule rule, PhoneRule phone, PhoneOrderField field) {
      boolean isPhone = PHONE.equals(rule.format());
      boolean canBeTooLong = rule.maxLength().isPresent() && !isPhone;
      return new Rule(
          String.valueOf(rule.required()),
          rule.maxLength().isPresent() ? String.valueOf(rule.maxLength().getAsInt()) : null,
          rule.maxCodePoints().isPresent() ? String.valueOf(rule.maxCodePoints().getAsInt()) : null,
          rule.format(),
          String.valueOf(rule.multiline()),
          isPhone
              ? phone.digits().stream().map(String::valueOf).collect(Collectors.joining(" "))
              : null,
          rule.required() ? field.required() : null,
          canBeTooLong ? field.tooLong() : null,
          rule.maxLength().isPresent() ? field.badFormat() : null);
    }
  }
}
