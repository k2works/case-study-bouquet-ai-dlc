package bouquet.web;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 要求の場所（経路と問い合わせ）のうち、残してよい項目だけを残す（NFR3.27、NFR4.11）。
 *
 * <p>既定は残さない。許可した名前と値の形（下の一覧）に合うものだけを、元の順で残す。検索の語（氏名、注文番号）、パスワードは、名前も値も残さない。
 * 失敗の画面の再読み込みの先、ログイン後の戻り先、社内の枠の現在地が、この場所を使う。
 */
public final class SafeLocation {
  private static final String NEW_DATE = "newDate";
  private static final String SHIP_DATE = "shipDate";
  private static final Pattern MONTH = Pattern.compile("[0-9]{4}-[0-9]{2}");
  private static final Pattern NUMBER = Pattern.compile("[0-9]{1,6}");
  private static final Pattern FLAG = Pattern.compile("true|false");
  private static final Pattern DATE = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}");
  private static final Pattern CODE = Pattern.compile("[A-Za-z0-9-]{1,40}");
  private static final Pattern WORD = Pattern.compile("[a-z-]{1,20}");

  /** 残す名前と、値の形。一覧にない名前は捨てる。 */
  private static final Map<String, Pattern> KEPT = kept();

  /** 残さないと決めた名前。検索の語、氏名、電話番号、パスワード類。 */
  private static final Set<String> DROPPED =
      Set.of(
          "name",
          "phoneNumber",
          "key",
          "password",
          "newPassword",
          "newPasswordAgain",
          "keyword",
          "q",
          "customerName",
          "email",
          "recipientName",
          "recipientAddress",
          "senderName",
          "message",
          "submissionKey",
          "temporaryPassword",
          "target");

  private SafeLocation() {}

  private static Map<String, Pattern> kept() {
    var kept = new LinkedHashMap<String, Pattern>();
    kept.put("page", NUMBER);
    kept.put("status", WORD);
    for (var name :
        Set.of(
            "from",
            "to",
            "date",
            "arrivalDate",
            "deliveryFrom",
            "deliveryTo",
            "shipFrom",
            "shipTo")) {
      kept.put(name, DATE);
    }
    // U6: 届け日の変更の新しい日（実在する日付だけ。isKept で確かめる）と、変更、取り消しの完了の印。
    kept.put(NEW_DATE, DATE);
    kept.put("changed", FLAG);
    kept.put("cancelled", FLAG);
    // U7: 結束と出荷。出荷日、月の範囲（月が 01 から 12 かは読むときに確かめる）、完了の印と件数。target は残さない。
    kept.put(SHIP_DATE, DATE);
    for (var name : Set.of("fromMonth", "toMonth", "month")) {
      kept.put(name, MONTH);
    }
    kept.put("bundledCount", NUMBER);
    kept.put("shippedCount", NUMBER);
    kept.put("couldNotShipped", FLAG);
    // U5: 注文の入力へ進む商品、前の届け先の写し、注文の完了の印。
    kept.put("copy", WORD);
    // U8: 個人情報を消した後の結果の印（completed、resumed）。得意先の番号と検索の語は残さない。
    kept.put("erasure", WORD);
    kept.put("placed", FLAG);
    kept.put("product", CODE);
    kept.put("kind", Pattern.compile("[a-z.-]{1,40}"));
    kept.put("reason", Pattern.compile("[a-z-]{1,30}"));
    for (var name :
        Set.of("item", "itemCode", "code", "productCode", "supplierId", "lot", "lotId", "number")) {
      kept.put(name, CODE);
    }
    // U4 の入荷の比べ。gaps は「日付 8 桁:本数」をコンマでつないだ形で、90 組まで。
    kept.put("gaps", Pattern.compile("[0-9:,]{0,2000}"));
    for (var name : Set.of("ordered", "required", "quantity", "after")) {
      kept.put(name, NUMBER);
    }
    kept.put("columns", Pattern.compile("[0-9]{1,3}"));
    kept.put("days", Pattern.compile("[0-9]{1,3}"));
    kept.put("saved", FLAG);
    kept.put("stopped", FLAG);
    // 戻り先は、形だけをここで確かめる。進んでよい画面かどうかは、進むときに SafeReturn が確かめる。
    kept.put(
        "next",
        Pattern.compile("/(?![/\\\\])[A-Za-z0-9/_.~%-]{0,200}(\\?[A-Za-z0-9=&_.~%:,-]{0,400})?"));
    kept.put("version", Pattern.compile("[0-9]{1,9}"));
    kept.put("confirmed", FLAG);
    kept.put("receptionHours", Pattern.compile("[0-9]{1,3}"));
    kept.put("isAdmin", FLAG);
    kept.put("staff", CODE);
    kept.put("staffId", CODE);
    return Map.copyOf(kept);
  }

  /** 残す名前の一覧。 */
  public static Set<String> keptNames() {
    return KEPT.keySet();
  }

  /** 残さないと決めた名前の一覧。 */
  public static Set<String> droppedNames() {
    return DROPPED;
  }

  /** 要求の経路と、残してよい問い合わせだけをつないだ場所。問い合わせの文字を読むのは、ここだけ。 */
  public static String of(HttpServletRequest request) {
    return of(request.getRequestURI(), request.getQueryString());
  }

  /** 経路と、残してよい問い合わせだけをつないだ場所。 */
  static String of(String path, @Nullable String query) {
    if (query == null || query.isEmpty()) {
      return path;
    }
    var kept = new StringBuilder();
    for (var pair : query.split("&", -1)) {
      if (isKept(pair)) {
        kept.append(kept.isEmpty() ? "" : "&").append(pair);
      }
    }
    return kept.isEmpty() ? path : path + "?" + kept;
  }

  private static boolean isKept(String pair) {
    var equals = pair.indexOf('=');
    if (equals <= 0) {
      return false;
    }
    var name = decode(pair.substring(0, equals));
    var value = decode(pair.substring(equals + 1));
    if (name == null || value == null) {
      return false;
    }
    var pattern = KEPT.get(name);
    if (pattern == null || !pattern.matcher(value).matches()) {
      return false;
    }
    return !(name.equals(NEW_DATE) || name.equals(SHIP_DATE)) || isRealDate(value);
  }

  /** 形が合っていても、2 月 30 日のような実在しない日付は残さない。 */
  private static boolean isRealDate(String value) {
    try {
      LocalDate.parse(value);
      return true;
    } catch (DateTimeException e) {
      return false;
    }
  }

  private static @Nullable String decode(String raw) {
    try {
      return URLDecoder.decode(raw, StandardCharsets.UTF_8);
    } catch (IllegalArgumentException e) {
      return null;
    }
  }
}
