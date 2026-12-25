package com.example.bouquet.staffui;

import com.example.bouquet.ordering.application.OrderCancellation;
import com.example.bouquet.ordering.application.OrderNumbers;
import java.util.Arrays;
import java.util.Optional;
import org.springframework.util.MultiValueMap;

/**
 * S2 に示す、受注の取り消しの知らせ（BR45.5、BR45.6、BR45.9、RD66、RD67、SD51）。保存先を読まず、アドレスの値と、S2
 * が読めたかどうかだけで選ぶ。文はひな型が持ち、ここは種類と受注番号だけを持つ。
 *
 * @param inquiryNumber 故障の知らせの問い合わせの番号。ほかの種類では空
 */
record CancelNotice(Kind kind, String orderNumber, String inquiryNumber) {

  /** 移った先の S2 のアドレスで、取り消しの答えを持つ値の名前。 */
  static final String CANCEL = "cancel";

  /** 知らせの種類。 */
  enum Kind {
    /** 取り消した。 */
    DONE,
    /** すでに取り消されていた。 */
    ALREADY,
    /** 出荷日の前日を過ぎていた。 */
    TOO_LATE,
    /** 取り消しは済んでいるが、受注を読み込めない。 */
    SETTLED_UNREADABLE,
    /** 取り消していないが、受注を読み込めない。 */
    KEPT_UNREADABLE,
    /** 送られた受注番号を読めない。 */
    UNREADABLE_NUMBER,
    /** 取り消しが故障した。 */
    FAULT
  }

  /** cancel=notFound の値。文を作らず、操作の場所だけを移す。 */
  private static final String NOT_FOUND = "notFound";

  /** 移った先の S2 に示す知らせ（RD66 の表）。内容を読めて状態が値に合うときと、一覧か内容を読めないときだけ示す。示さないときは空。 */
  static Optional<CancelNotice> of(MultiValueMap<String, String> query, DetailReading reading) {
    Optional<String> number = numberIn(query);
    Optional<Answer> answer = PhoneOrderNotice.only(query, CANCEL).flatMap(Answer::of);
    if (number.isEmpty() || answer.isEmpty()) {
      return Optional.empty();
    }
    return switch (reading.kind()) {
      case READ ->
          reading
              .detail()
              .filter(detail -> detail.cancellation() == answer.get().state)
              .map(_ -> new CancelNotice(answer.get().read, number.get(), ""));
      case LIST_FAILED, DETAIL_FAILED ->
          Optional.of(new CancelNotice(answer.get().unreadable, number.get(), ""));
      case NOT_FOUND -> Optional.empty();
    };
  }

  /** cancel=notFound で、内容が見つからなかったか。そのときは、見つからない文に操作の場所を移す（RD75）。 */
  static boolean pointsToMissing(MultiValueMap<String, String> query, DetailReading reading) {
    return numberIn(query).isPresent()
        && PhoneOrderNotice.only(query, CANCEL).filter(NOT_FOUND::equals).isPresent()
        && reading.kind() == DetailReading.Kind.NOT_FOUND;
  }

  /** 受注番号。値がちょうど 1 つで、決まった形のときだけ使う（SD51）。 */
  private static Optional<String> numberIn(MultiValueMap<String, String> query) {
    return PhoneOrderNotice.only(query, PhoneOrderNotice.ORDER).filter(OrderNumbers::isWellFormed);
  }

  /**
   * アドレスの cancel の値ごとの、知らせの種類。
   *
   * @param state 読めたときに、知らせを示す今の状態
   * @param read 読めて状態が合うときの種類
   * @param unreadable 一覧か内容を読めないときの種類
   */
  private enum Answer {
    DONE("done", OrderCancellation.ALREADY_CANCELLED, Kind.DONE, Kind.SETTLED_UNREADABLE),
    ALREADY("already", OrderCancellation.ALREADY_CANCELLED, Kind.ALREADY, Kind.SETTLED_UNREADABLE),
    TOO_LATE("tooLate", OrderCancellation.TOO_LATE, Kind.TOO_LATE, Kind.KEPT_UNREADABLE);

    private final String value;
    private final OrderCancellation state;
    private final Kind read;
    private final Kind unreadable;

    Answer(String value, OrderCancellation state, Kind read, Kind unreadable) {
      this.value = value;
      this.state = state;
      this.read = read;
      this.unreadable = unreadable;
    }

    private static Optional<Answer> of(String value) {
      return Arrays.stream(values()).filter(answer -> answer.value.equals(value)).findFirst();
    }
  }

  /** 受注番号を読めない POST の答えの知らせ。 */
  static CancelNotice unreadableNumber() {
    return new CancelNotice(Kind.UNREADABLE_NUMBER, "", "");
  }

  /** 取り消しの故障の知らせ。 */
  static CancelNotice fault(String inquiryNumber) {
    return new CancelNotice(Kind.FAULT, "", inquiryNumber);
  }

  /** 色の名前（success、info、error）。 */
  public String tone() {
    return switch (kind) {
      case DONE -> "success";
      case ALREADY, UNREADABLE_NUMBER -> "info";
      case TOO_LATE, SETTLED_UNREADABLE, KEPT_UNREADABLE, FAULT -> "error";
    };
  }

  /** 役割（status か alert）。誤りの色の知らせだけが alert。 */
  public String role() {
    return tone().equals("error") ? "alert" : "status";
  }

  /** 示したあとに、アドレスから cancel の値を除くか。移った先の S2 の知らせだけが除く。 */
  public boolean dropsAddressValue() {
    return kind != Kind.UNREADABLE_NUMBER && kind != Kind.FAULT;
  }

  /** 文字にしたときは、種類と受注番号だけを出す。 */
  @Override
  public String toString() {
    return "CancelNotice[" + kind + " " + orderNumber + "]";
  }
}
