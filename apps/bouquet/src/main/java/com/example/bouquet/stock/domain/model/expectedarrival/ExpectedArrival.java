package com.example.bouquet.stock.domain.model.expectedarrival;

import com.example.bouquet.stock.domain.model.DomainViolation;
import org.jmolecules.ddd.annotation.Entity;

import java.time.LocalDate;

/**
 * 入荷予定
 *
 * <p>発注済で未入荷の数量。入荷予定日から 1 つのロットとして数える。品質維持期限は、登録時の品質維持日数で決める。
 */
@Entity
public record ExpectedArrival(long purchaseOrderId, LocalDate expectedDate, int quantity, int shelfLifeDays) {

    public ExpectedArrival {
        if (expectedDate == null) {
            throw new DomainViolation("expectedDate", "入荷予定日は必須です");
        }
        if (quantity < 1) {
            throw new DomainViolation("quantity", "入荷予定の数量は 1 以上にしてください");
        }
        if (shelfLifeDays < 1) {
            throw new DomainViolation("shelfLifeDays", "品質維持日数は 1 以上にしてください");
        }
    }

    public LocalDate expiryDate() {
        return expectedDate.plusDays(shelfLifeDays);
    }
}
