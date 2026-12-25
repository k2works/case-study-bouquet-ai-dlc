package com.example.bouquet.stock.domain.model.disposal;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * 廃棄の理由
 *
 * <p>期限切れ・傷み・棚卸の差異（減る方向）・その他。
 */
@ValueObject
public enum DisposalReason {
    EXPIRED("期限切れ"),
    DAMAGED("傷み"),
    STOCKTAKE_DIFFERENCE("棚卸の差異"),
    OTHER("その他");

    private final String label;

    DisposalReason(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
