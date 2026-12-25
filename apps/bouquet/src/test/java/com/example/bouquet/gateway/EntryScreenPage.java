package com.example.bouquet.gateway;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.web.util.HtmlUtils;

/** C2 の答えの文字から、欄の属性と誤りの文を読む。入り口の試験が使う（SD24 の比べ方 (2)）。 */
final class EntryScreenPage {

  /** 業務の欄の名前と、画面の欄の id。CT4 の欄の順。 */
  static final Map<String, String> SCREEN_IDS = screenIds();

  private static final Pattern FIELD_ERROR =
      Pattern.compile(
          "<p class=\"field-error\" id=\"([A-Za-z]+)-error\" data-error-kind=\"([A-Za-z]+)\">誤り：([^<]*)</p>");
  private static final Pattern ATTRIBUTE =
      Pattern.compile("\\b(data-(?:rule|message)-[a-z-]+)=\"([^\"]*)\"");
  private static final Pattern ERROR_LIST_ITEM =
      Pattern.compile("<li><a href=\"#([A-Za-z]+)\">([^<]*)</a></li>");

  private EntryScreenPage() {}

  /**
   * 欄の下に示した誤り。
   *
   * @param id 画面の欄の id
   * @param kind data-error-kind の値
   * @param text 文。「誤り：」は除く
   */
  record ShownError(String id, String kind, String text) {}

  /** 欄の下の誤りを、画面の上からの順に読む。 */
  static List<ShownError> fieldErrors(String page) {
    return FIELD_ERROR
        .matcher(page)
        .results()
        .map(found ->
            new ShownError(found.group(1), found.group(2), HtmlUtils.htmlUnescape(found.group(3))))
        .toList();
  }

  /** 先頭の誤りの一覧の、欄の id と文を、並びのまま読む。 */
  static Map<String, String> errorList(String page) {
    Map<String, String> items = new LinkedHashMap<>();
    ERROR_LIST_ITEM
        .matcher(page)
        .results()
        .forEach(found -> items.put(found.group(1), HtmlUtils.htmlUnescape(found.group(2))));
    return items;
  }

  /** 画面の欄の id を持つ要素の、data-rule-* と data-message-* の属性。 */
  static Map<String, String> ruleAttributes(String page, String id) {
    Matcher element =
        Pattern.compile("<(?:input|select|textarea)\\b[^>]*\\bid=\"" + id + "\"[^>]*>")
            .matcher(page);
    if (!element.find()) {
      throw new AssertionError("欄がない：" + id);
    }
    Map<String, String> attributes = new LinkedHashMap<>();
    ATTRIBUTE
        .matcher(element.group())
        .results()
        .forEach(found -> attributes.put(found.group(1), HtmlUtils.htmlUnescape(found.group(2))));
    return attributes;
  }

  /** 届け日の欄の下の「（範囲）を選べます」の、範囲の部分。 */
  static String period(String page) {
    Matcher hint = Pattern.compile("id=\"deliveryDate-hint\"[^>]*>([^<]*)を選べます<").matcher(page);
    if (!hint.find()) {
      throw new AssertionError("届け日の範囲の書き方がない");
    }
    return hint.group(1);
  }

  private static Map<String, String> screenIds() {
    Map<String, String> ids = new LinkedHashMap<>();
    ids.put("deliveryDate", "deliveryDate");
    ids.put("recipient.name", "recipientName");
    ids.put("recipient.address", "recipientAddress");
    ids.put("recipient.phone", "recipientPhone");
    ids.put("message", "message");
    ids.put("customer.name", "customerName");
    ids.put("customer.phone", "customerPhone");
    ids.put("customer.email", "customerEmail");
    return Collections.unmodifiableMap(ids);
  }
}
