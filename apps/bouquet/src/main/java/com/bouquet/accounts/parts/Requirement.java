package com.bouquet.accounts.parts;

import com.bouquet.shared.OperatorKind;
import com.bouquet.shared.Role;
import java.util.Set;

/**
 * 入口を使える人です（契約 C1 の require）。
 *
 * @param roles 使える役割。1 つでも持っていれば通す。得意先では空
 */
public record Requirement(OperatorKind kind, Set<Role> roles) {

  public Requirement {
    roles = Set.copyOf(roles);
  }

  /** 得意先だけが使える入口です。 */
  public static Requirement customer() {
    return new Requirement(OperatorKind.CUSTOMER, Set.of());
  }

  /** 役割のどれかを持つスタッフだけが使える入口です。 */
  public static Requirement staff(Role... roles) {
    return new Requirement(OperatorKind.STAFF, Set.of(roles));
  }
}
