package com.example.bouquet.account.domain.model.account;

import org.jmolecules.ddd.annotation.ValueObject;

/** ロール（NFR-S-02）。スタッフ 4 種と得意先。 */
@ValueObject
public enum Role {
    ORDER_STAFF("受注スタッフ", true),
    PROCUREMENT_STAFF("仕入スタッフ", true),
    FLORIST("フローリスト", true),
    OWNER("経営者", true),
    CUSTOMER("得意先", false);

    private final String label;
    private final boolean staff;

    Role(String label, boolean staff) {
        this.label = label;
        this.staff = staff;
    }

    public String label() {
        return label;
    }

    public boolean isStaff() {
        return staff;
    }
}
