package com.example.bouquet.inventory.domain;

import com.example.bouquet.shared.FieldError;
import com.example.bouquet.shared.InputText;
import com.example.bouquet.shared.WholeNumber;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 実際に届いた花材の入力。届いた文字のまま受け取る。
 *
 * @param arrivedOn 届いた日
 * @param quantity 届いた本数
 * @param alreadyCounted 在庫を入力したときに、もう数えたか。yes か no。ほかの文字は、答えがないものとする（SD9）
 */
public record Receipt(String arrivedOn, String quantity, String alreadyCounted) {

  /** 在庫に足すかどうか。 */
  public enum Decision {
    /** 在庫に足す。 */
    ADD,
    /** 在庫は変えず、予定だけを消す。 */
    KEEP,
    /** もう数えたかの答えがないと決められない。 */
    ASK
  }

  /** 前後の空白を除く。 */
  public Receipt {
    arrivedOn = InputText.strip(arrivedOn);
    quantity = InputText.strip(quantity);
    alreadyCounted = InputText.strip(alreadyCounted);
  }

  /** 見つかった誤りをすべて返す（BR11.4）。 */
  public List<FieldError> errors(LocalDate today) {
    List<FieldError> errors = new ArrayList<>();
    Optional<LocalDate> date = date();
    if (date.isEmpty()) {
      // 日付として読めない文字は、選んでいないのと同じに扱う
      errors.add(FieldError.required("arrivedOn"));
    } else if (date.get().isAfter(today)) {
      errors.add(FieldError.futureDate("arrivedOn"));
    }
    if (quantity.isEmpty()) {
      errors.add(FieldError.required("quantity"));
    } else if (WholeNumber.parse(quantity).isEmpty()) {
      errors.add(FieldError.notNonNegativeInteger("quantity"));
    }
    return List.copyOf(errors);
  }

  /** 誤りがないときの、届いた入荷分。 */
  public Lot lot() {
    return new Lot(date().orElseThrow(), WholeNumber.parse(quantity).orElseThrow());
  }

  /** 在庫に足すかどうかを決める。答えは、要るときだけ使う（BR11.3、BR11.5、RD9）。 */
  public Decision decide(Stock stock) {
    Lot lot = lot();
    if (lot.quantity() == 0) {
      return Decision.KEEP;
    }
    if (lot.arrivedOn().isAfter(stock.countedAt().toLocalDate())) {
      return Decision.ADD;
    }
    return switch (alreadyCounted) {
      case "yes" -> Decision.KEEP;
      case "no" -> Decision.ADD;
      default -> Decision.ASK;
    };
  }

  private Optional<LocalDate> date() {
    return InputText.date(arrivedOn);
  }
}
