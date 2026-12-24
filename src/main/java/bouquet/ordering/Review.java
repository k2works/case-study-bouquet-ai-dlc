package bouquet.ordering;

import bouquet.ordering.calculation.OrderInputRules;
import java.time.LocalDate;

/** 確かめの画面（C3）に示す内容。商品の名前と価格は、今の基本情報から読んだもので、確定のときに受注へ写す。 */
public record Review(
    String productCode,
    String productName,
    int price,
    LocalDate deliveryDate,
    LocalDate shipDate,
    OrderInputRules.Checked input) {}
