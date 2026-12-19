package com.bouquet.accounts.internal;

import com.bouquet.shared.Role;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.MappedCollection;
import org.springframework.data.relational.core.mapping.Table;

/**
 * スタッフのアカウントです。今は初期データだけから作ります。
 *
 * @param staffId 保存する前は null
 * @param email 前後の空白を除き、小文字にそろえた値
 * @param passwordHash 元のパスワードに戻せない値
 * @param active 停止されていれば false。ログインも操作もできない（BR9.4、BR12.5）
 */
@Table(schema = "accounts", name = "staff_member")
record StaffMember(
    @Id Long staffId,
    String name,
    String email,
    String passwordHash,
    boolean active,
    @MappedCollection(idColumn = "staff_id") Set<StaffRole> roles) {

  /** 有効なスタッフを、保存する前の形で作ります。 */
  static StaffMember withRoles(String name, String email, String passwordHash, Set<Role> roles) {
    return new StaffMember(
        null,
        name,
        email,
        passwordHash,
        true,
        roles.stream().map(StaffRole::new).collect(Collectors.toUnmodifiableSet()));
  }

  Set<Role> roleSet() {
    return roles.stream().map(StaffRole::role).collect(Collectors.toUnmodifiableSet());
  }

  /** スタッフが持つ役割の 1 行です。 */
  @Table(schema = "accounts", name = "staff_role")
  record StaffRole(Role role) {}
}
