package com.bouquet.accounts.internal;

import com.bouquet.shared.Role;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.MappedCollection;
import org.springframework.data.relational.core.mapping.Table;

/**
 * スタッフのアカウントです。U1 では初期データだけから作ります。
 *
 * @param staffId 保存する前は null
 * @param email 前後の空白を除き、小文字にそろえた値
 * @param passwordHash 元のパスワードに戻せない値
 */
@Table(schema = "accounts", name = "staff_member")
record StaffMember(
    @Id Long staffId,
    String name,
    String email,
    String passwordHash,
    @MappedCollection(idColumn = "staff_id") Set<StaffRole> roles) {

  static StaffMember withRoles(String name, String email, String passwordHash, Set<Role> roles) {
    return new StaffMember(
        null,
        name,
        email,
        passwordHash,
        roles.stream().map(StaffRole::new).collect(Collectors.toUnmodifiableSet()));
  }

  Set<Role> roleSet() {
    return roles.stream().map(StaffRole::role).collect(Collectors.toUnmodifiableSet());
  }

  /** スタッフが持つ役割の 1 行です。 */
  @Table(schema = "accounts", name = "staff_role")
  record StaffRole(Role role) {}
}
