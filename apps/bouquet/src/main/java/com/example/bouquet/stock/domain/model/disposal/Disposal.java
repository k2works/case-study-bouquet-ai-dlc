package com.example.bouquet.stock.domain.model.disposal;

import com.example.bouquet.stock.domain.model.DomainViolation;
import org.jmolecules.ddd.annotation.Entity;

import java.time.LocalDate;

/**
 * 廃棄
 *
 * <p>ロットを選んで処分した記録。理由が「その他」のときは、説明が必須。
 *
 * @param id 廃棄 ID。保存前は null
 * @param note 説明。理由が「その他」のとき必須
 */
@Entity
public record Disposal(Long id, long lotId, int quantity, DisposalReason reason, String note, LocalDate disposedDate) {

    public Disposal {
        if (quantity < 1) {
            throw new DomainViolation("quantity", "廃棄の数量は 1 以上にしてください");
        }
        if (reason == null) {
            throw new DomainViolation("reason", "理由を選んでください");
        }
        if (reason == DisposalReason.OTHER && (note == null || note.isBlank())) {
            throw new DomainViolation("note", "理由が「その他」のときは、説明を入力してください");
        }
        if (disposedDate == null) {
            throw new DomainViolation("disposedDate", "廃棄の日は必須です");
        }
    }
}
