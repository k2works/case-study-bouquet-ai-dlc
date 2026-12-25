package com.example.bouquet.stock.domain.model.lot;

import com.example.bouquet.stock.domain.model.DomainViolation;
import org.jmolecules.ddd.annotation.Entity;

import java.time.LocalDate;

/**
 * ロット
 *
 * <p>入荷した単品のまとまり。品質維持期限は入荷の時点で確定し、期限の日まで使える。
 *
 * @param id ロット ID。保存前は null
 */
@Entity
public record Lot(Long id, LocalDate arrivalDate, LocalDate expiryDate, int quantity) {

    public Lot {
        if (arrivalDate == null || expiryDate == null) {
            throw new DomainViolation("arrivalDate", "入荷日と品質維持期限は必須です");
        }
        if (expiryDate.isBefore(arrivalDate)) {
            throw new DomainViolation("expiryDate", "品質維持期限は入荷日以降にしてください");
        }
        if (quantity < 0) {
            throw new DomainViolation("quantity", "残りの数量は 0 以上にしてください");
        }
    }

    /** 入荷したロットを作る。期限は入荷日 + 品質維持日数。 */
    public static Lot arrived(LocalDate arrivalDate, int shelfLifeDays, int quantity) {
        if (quantity < 1) {
            throw new DomainViolation("quantity", "入荷の数量は 1 以上にしてください");
        }
        if (shelfLifeDays < 1) {
            throw new DomainViolation("shelfLifeDays", "品質維持日数は 1 以上にしてください");
        }
        return new Lot(null, arrivalDate, arrivalDate.plusDays(shelfLifeDays), quantity);
    }

    /** 残りの数量を減らす。 */
    public Lot reduce(int amount) {
        if (amount < 1 || amount > quantity) {
            throw new DomainViolation("quantity", "数量は 1 以上で、ロットの残り（" + quantity + "）以下にしてください");
        }
        return new Lot(id, arrivalDate, expiryDate, quantity - amount);
    }
}
