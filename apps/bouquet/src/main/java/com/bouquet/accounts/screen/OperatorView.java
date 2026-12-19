package com.bouquet.accounts.screen;

import com.bouquet.shared.OperatorKind;
import com.bouquet.shared.Role;
import java.util.Set;

/** 画面に出す操作者です（契約 C1）。メニューと氏名の表示に使い、許可の判断には使いません。 */
public record OperatorView(OperatorKind kind, String name, Set<Role> roles) {

  public OperatorView {
    roles = Set.copyOf(roles);
  }
}
