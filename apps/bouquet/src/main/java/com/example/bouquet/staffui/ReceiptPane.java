package com.example.bouquet.staffui;

import com.example.bouquet.shared.InputText;
import com.example.bouquet.shared.WholeNumber;
import java.util.Objects;
import org.springframework.util.MultiValueMap;

/**
 * S4 の入荷の窓（W13、RD16）。
 *
 * @param arrivalId 届いた予定の番号
 * @param arrivedOn 入荷日の欄の値。届いた文字のまま
 * @param quantity 本数の欄の値。届いた文字のまま
 * @param alreadyCounted もう数えたかの答え。届いた文字のまま。答えていなければ空
 * @param opens 画面を示したときに、窓を開き直すか
 * @param asks もう数えたかを尋ねるか
 */
record ReceiptPane(
    String arrivalId,
    String arrivedOn,
    String quantity,
    String alreadyCounted,
    boolean opens,
    boolean asks) {

  /** 閉じた窓。値は、行の「入荷した」を押したときに入れる。 */
  static final ReceiptPane CLOSED = new ReceiptPane("", "", "", "", false, false);

  /** 画面から送られた窓。開き直すときに使う。答えは尋ねたときだけ届くので、答えがあれば質問も残す。 */
  static ReceiptPane read(MultiValueMap<String, String> sent) {
    String answer = valueOf(sent, "alreadyCounted");
    return new ReceiptPane(
        valueOf(sent, "receivedArrivalId"),
        valueOf(sent, "receivedOn"),
        valueOf(sent, "receivedQuantity"),
        answer,
        true,
        !answer.isEmpty());
  }

  /** もう数えたかを尋ねる窓にする。 */
  ReceiptPane asking() {
    return new ReceiptPane(arrivalId, arrivedOn, quantity, alreadyCounted, opens, true);
  }

  /** 受け付けた本数。頭の 0 や空白を除いた、実際に足した数。 */
  int count() {
    return WholeNumber.parse(InputText.strip(quantity)).orElseThrow();
  }

  private static String valueOf(MultiValueMap<String, String> sent, String name) {
    return Objects.requireNonNullElse(sent.getFirst(name), "");
  }
}
