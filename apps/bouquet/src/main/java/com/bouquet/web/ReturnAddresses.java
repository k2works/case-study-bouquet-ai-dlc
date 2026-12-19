package com.bouquet.web;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 1 つの種類のログインで使える、戻り先の一覧です（BR10.6、NFR5.11）。後のユニットは、自分の画面の行を足します。
 *
 * <p>送られた文字をそのまま移り先にすることはありません。合った行の型に、取り出した番号を入れて作り直します。
 *
 * @param loginAddress ログインの画面のアドレス
 */
public record ReturnAddresses(String loginAddress, List<Row> rows) {

  /** アドレスに付ける値の名前です。 */
  public static final String PARAMETER = "return";

  private static final int MAX_LENGTH = 200;

  public ReturnAddresses {
    rows = List.copyOf(rows);
  }

  public static ReturnAddresses of(String loginAddress, Row... rows) {
    return new ReturnAddresses(loginAddress, List.of(rows));
  }

  /** 送られた戻り先を確かめ、作り直します。一覧に合わなければ捨てます。 */
  public ReturnAddress accept(String sent) {
    if (sent == null || sent.length() > MAX_LENGTH) {
      return ReturnAddress.NONE;
    }
    return rows.stream()
        .map(Row::target)
        .flatMap(target ->
            NumberTemplate.numbersIn(target, sent).stream()
                .map(numbers -> NumberTemplate.fill(target, numbers::get)))
        .findFirst()
        .orElse(ReturnAddress.NONE);
  }

  /** 今の呼び出しの画面から作る、戻り先です。 */
  public ReturnAddress ofCurrentScreen() {
    HttpServletRequest request =
        ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes()).getRequest();
    return after(request.getMethod() + " " + request.getRequestURI(), request::getParameter);
  }

  /**
   * 開いた画面に合う行から、戻り先を作ります。
   *
   * @param opened 「GET /orders/00012」のように、送り方とアドレスを並べたもの
   * @param parameter 送られた値を、名前で読む
   */
  ReturnAddress after(String opened, UnaryOperator<String> parameter) {
    for (Row row : rows) {
      Optional<Map<String, String>> inPath = NumberTemplate.numbersIn(row.opened(), opened);
      if (inPath.isPresent()) {
        Map<String, String> numbers = inPath.get();
        return NumberTemplate.fill(
            row.target(),
            name -> numbers.containsKey(name) ? numbers.get(name) : parameter.apply(name));
      }
    }
    return ReturnAddress.NONE;
  }

  /** 戻り先と知らせを付けた、ログインの画面のアドレスです。 */
  public String login(ReturnAddress returnAddress, LoginNotice notice) {
    return withReturn(loginAddress, returnAddress, notice);
  }

  /** 戻り先と知らせを付けたアドレスです。知らせがなければ null を渡します。 */
  public static String withReturn(String path, ReturnAddress returnAddress, LoginNotice notice) {
    List<String> values = new ArrayList<>();
    if (returnAddress.isPresent()) {
      values.add(
          PARAMETER + "=" + URLEncoder.encode(returnAddress.address(), StandardCharsets.UTF_8));
    }
    if (notice != null) {
      values.add(LoginNotice.PARAMETER + "=" + notice.value());
    }
    return values.isEmpty() ? path : path + "?" + String.join("&", values);
  }

  /**
   * 戻り先の表の 1 行です。番号として受け取る値は {名前} と書きます。
   *
   * @param opened 開いていた、または開こうとした画面の、送り方とアドレスの型
   * @param target ログインの後に開く画面の型
   */
  public record Row(String opened, String target) {}

  /** 番号の入る型を読み書きします。番号は、1〜18 桁の半角の数字だけです。 */
  private static final class NumberTemplate {

    private static final String NUMBER = "[0-9]{1,18}";
    private static final Pattern SLOT = Pattern.compile("\\{([A-Za-z]+)}");

    private NumberTemplate() {}

    /** 全体が型に合うときだけ、番号を名前ごとに取り出します。 */
    static Optional<Map<String, String>> numbersIn(String template, String text) {
      List<String> names = SLOT.matcher(template).results().map(slot -> slot.group(1)).toList();
      StringBuilder pattern = new StringBuilder();
      for (String fixed : SLOT.split(template, -1)) {
        pattern.append(pattern.isEmpty() ? "" : "(" + NUMBER + ")").append(Pattern.quote(fixed));
      }
      Matcher matcher = Pattern.compile(pattern.toString()).matcher(text);
      if (!matcher.matches()) {
        return Optional.empty();
      }
      Map<String, String> numbers = new HashMap<>();
      for (int i = 0; i < names.size(); i++) {
        numbers.put(names.get(i), matcher.group(i + 1));
      }
      return Optional.of(numbers);
    }

    /** 型に番号を入れます。1 つでも番号でなければ、戻り先はないものとします。 */
    static ReturnAddress fill(String template, UnaryOperator<String> number) {
      Map<String, String> numbers = new HashMap<>();
      for (String name : SLOT.matcher(template).results().map(slot -> slot.group(1)).toList()) {
        String value = number.apply(name);
        if (value == null || !value.matches(NUMBER)) {
          return ReturnAddress.NONE;
        }
        numbers.put(name, value);
      }
      return new ReturnAddress(
          SLOT.matcher(template).replaceAll(slot -> numbers.get(slot.group(1))), numbers);
    }
  }
}
