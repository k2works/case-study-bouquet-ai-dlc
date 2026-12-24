package com.bouquet.accounts.parts;

import com.bouquet.shared.Role;
import java.util.Set;

/**
 * 追加するスタッフです（BR31.1）。
 *
 * <p>パスワードは文字の配列で渡します。受け取った側は、保存用の値を作ったらすぐ、配列を 0 で埋めます。文字には出しません。
 *
 * @param roles 役割。1 つ以上
 */
public record NewStaff(String name, String email, Set<Role> roles, char[] password) {

  public NewStaff {
    roles = Set.copyOf(roles);
  }

  @Override
  public String toString() {
    return "NewStaff[***]";
  }
}
