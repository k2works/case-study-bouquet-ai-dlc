package com.bouquet.accounts.parts;

import com.bouquet.shared.OperatorKind;
import com.bouquet.shared.Role;
import java.util.Set;

/**
 * 確かめた操作者です（契約 C1）。
 *
 * @param id 得意先またはスタッフの番号
 * @param roles 役割。得意先では空
 */
public record Operator(OperatorKind kind, long id, String name, Set<Role> roles) {

  public Operator {
    roles = Set.copyOf(roles);
  }
}
