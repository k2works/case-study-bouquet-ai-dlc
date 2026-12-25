package com.example.bouquet.staffui;

import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.OrderNumbers;
import com.example.bouquet.ordering.application.OrderStatus;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.util.MultiValueMap;

/**
 * S2 に示す、電話の注文の知らせ（BR39.4、BR39.8）。保存先を読まず、アドレスの値と、S2 が読めたかどうかだけで選ぶ。
 *
 * @param texts 知らせの文。上から順に示す
 * @param kind 知らせの種類。読めなければ、内容を示せないことを伝える知らせになる
 */
record PhoneOrderNotice(List<String> texts, Kind kind) {

  static final String ORDER = "order";
  static final String PHONE_ORDER = "phoneOrder";
  static final String DIFFERS = "differs";

  private static final Set<String> OUTCOMES = Set.of("placed", "resent");

  /** 知らせの種類。 */
  enum Kind {
    /** 受け付けた。 */
    PLACED,
    /** 受け付けたが、受注を読み込めない。 */
    UNREADABLE,
    /** 受け付けた受注が、取り消されている（BR45.8）。 */
    CANCELLED
  }

  /** S2 がその受注を読めたか。 */
  public boolean readable() {
    return kind != Kind.UNREADABLE;
  }

  /** 色の名前（success か error）。受け付けたと伝える知らせだけが成功の色。 */
  public String tone() {
    return kind == Kind.PLACED ? "success" : "error";
  }

  /** 役割（status か alert）。誤りの色の知らせは alert。 */
  public String role() {
    return kind == Kind.PLACED ? "status" : "alert";
  }

  /** 示す知らせ。示さないときは空。 */
  static Optional<PhoneOrderNotice> of(MultiValueMap<String, String> query, DetailReading reading) {
    Optional<String> number = only(query, ORDER).filter(OrderNumbers::isWellFormed);
    Optional<String> outcome = only(query, PHONE_ORDER).filter(OUTCOMES::contains);
    if (number.isEmpty() || outcome.isEmpty()) {
      return Optional.empty();
    }
    return switch (reading.kind()) {
      case READ ->
          reading
              .detail()
              .filter(detail -> detail.summary().channel() == OrderChannel.PHONE)
              .map(detail ->
                  detail.summary().status() == OrderStatus.CANCELLED
                      ? cancelled(number.get())
                      : placed(number.get(), differs(query, outcome.get())));
      case LIST_FAILED, DETAIL_FAILED -> Optional.of(unreadable(number.get()));
      case NOT_FOUND -> Optional.empty();
    };
  }

  private static PhoneOrderNotice placed(String number, boolean differs) {
    String placed = "電話の注文 " + number + " を受け付けました";
    return new PhoneOrderNotice(
        differs ? List.of(placed, "先に送った内容で、受け付けています。直した内容は入っていません") : List.of(placed),
        Kind.PLACED);
  }

  /** 送り直しの答えの受注が、取り消されている（BR45.8）。「受け付けました」とは伝えない。 */
  private static PhoneOrderNotice cancelled(String number) {
    return new PhoneOrderNotice(
        List.of("受注 " + number + " は取り消されています。この内容は受け付けていません。新しく受け付けるときは、「電話の注文を入力する」から入力し直してください"),
        Kind.CANCELLED);
  }

  private static PhoneOrderNotice unreadable(String number) {
    return new PhoneOrderNotice(
        List.of("電話の注文 " + number + " は受け付けています。受注を読み込めないため、内容を示せません。入力し直さないでください"),
        Kind.UNREADABLE);
  }

  /** 直した内容が入っていないことは、送り直しで、値がちょうど 1 つの yes のときだけ伝える。 */
  private static boolean differs(MultiValueMap<String, String> query, String outcome) {
    return outcome.equals("resent") && only(query, DIFFERS).filter("yes"::equals).isPresent();
  }

  /** 名前の値が、ちょうど 1 つあるときだけ返す。 */
  static Optional<String> only(MultiValueMap<String, String> query, String name) {
    List<String> values = query.get(name);
    return values == null || values.size() != 1 ? Optional.empty() : Optional.of(values.get(0));
  }
}
