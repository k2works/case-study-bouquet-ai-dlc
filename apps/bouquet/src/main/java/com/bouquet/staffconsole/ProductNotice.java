package com.bouquet.staffconsole;

import com.bouquet.web.FormInput;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * 商品を保存した後に、一覧の上に出す知らせです（NFR2.10）。
 *
 * <p>アドレスには、知らせの種類と商品の番号だけを付けます。名前は一覧から取り、知らない種類と、一覧にない番号は無視します。
 *
 * @param kind 知らせの種類の、アドレスでの名前
 * @param text 知らせの文章
 */
public record ProductNotice(String kind, String text) {

  /** 知らせの種類です。 */
  enum Kind {
    REGISTERED("を登録しました。"),
    SAVED("を保存しました。"),
    STOPPED("の販売を止めました。"),
    RESUMED("を販売中に戻しました。");

    private final String text;

    Kind(String text) {
      this.text = text;
    }

    /** 知らせを付けて一覧を開き直すアドレスです。 */
    String listAddress(String list, long productId) {
      return list + "?" + parameter() + "=" + productId;
    }

    private String parameter() {
      return name().toLowerCase(Locale.ROOT);
    }
  }

  /**
   * アドレスに付いた値から、知らせを作ります。出すものがなければ null です。
   *
   * @param names 一覧にある商品の、番号と名前
   * @param kinds その一覧で使う種類
   */
  static ProductNotice in(FormInput query, Map<String, String> names, Kind... kinds) {
    return Stream.of(kinds)
        .filter(kind -> names.containsKey(query.get(kind.parameter())))
        .findFirst()
        .map(kind ->
            new ProductNotice(kind.parameter(), names.get(query.get(kind.parameter())) + kind.text))
        .orElse(null);
  }
}
