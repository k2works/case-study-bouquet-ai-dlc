package com.bouquet.accounts.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bouquet.shared.Role;
import com.bouquet.shared.SetupException;
import com.bouquet.testing.DatabaseTest;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.support.TransactionTemplate;

/** 開発用の初期データを確かめます（BR7.1、BR7.2、NFR4.6）。 */
@Tag("u1")
class StaffSeederTest extends DatabaseTest {

  private static final String PURCHASER_SETTING = "BOUQUET_STAFF_PURCHASER_PASSWORD";

  @Autowired private StaffMemberRepository staffMembers;
  @Autowired private PasswordHasher passwordHasher;
  @Autowired private TransactionTemplate transaction;

  private final MockEnvironment environment = new MockEnvironment();

  @BeforeEach
  void 開発用の設定とパスワードを用意する() {
    environment.setActiveProfiles("dev");
    for (StaffSeeder.SeedStaff staff : StaffSeeder.SEED_STAFF) {
      environment.setProperty(staff.passwordSetting(), UUID.randomUUID().toString());
    }
  }

  @Test
  void 全役割の_1_人と_役割を_1_つだけ持つ_3_人を作る() {
    seed();

    assertThat(countOf("accounts.staff_member")).isEqualTo(4);
    assertThat(rolesOf("staff-all@example.com")).containsExactlyInAnyOrder(Role.values());
    assertThat(rolesOf("florist@example.com")).containsExactly(Role.FLORIST);
    assertThat(rolesOf("purchaser@example.com")).containsExactly(Role.PURCHASER);
    assertThat(rolesOf("order-clerk@example.com")).containsExactly(Role.ORDER_CLERK);
  }

  @Test
  void 設定したパスワードでログインできる形で保存する() {
    seed();

    assertThat(
            passwordHasher.matches(
                environment.getProperty(PURCHASER_SETTING),
                staffMembers.findByEmail("purchaser@example.com").orElseThrow().passwordHash()))
        .isTrue();
  }

  @Test
  void もう一度動かしても人数は増えず_今いる人はそのまま残る() {
    seed();
    String before = jdbc.queryForList("select * from accounts.staff_member").toString();

    seed();

    assertThat(jdbc.queryForList("select * from accounts.staff_member").toString())
        .as("スタッフの表の中身")
        .matches(after -> after.equals(before), "前と同じ");
  }

  @Test
  void 開発用かテスト用の設定でなければ_何も作らずに止まる() {
    environment.setActiveProfiles("production");

    assertThatThrownBy(this::seed).isInstanceOf(SetupException.class).hasMessageContaining("開発用");
    assertThat(countOf("accounts.staff_member")).isZero();
  }

  @Test
  void パスワードの設定がなければ_設定の名前だけを出して_何も作らずに止まる() {
    environment.setProperty(PURCHASER_SETTING, "");

    assertThatThrownBy(this::seed)
        .isInstanceOf(SetupException.class)
        .hasMessageContaining(PURCHASER_SETTING)
        .hasMessageNotContaining("BOUQUET_STAFF_FLORIST_PASSWORD");
    assertThat(countOf("accounts.staff_member")).isZero();
  }

  @Test
  void パスワードが短ければ_値を出さずに止まる() {
    environment.setProperty(PURCHASER_SETTING, "mijikai-ai");

    assertThatThrownBy(this::seed)
        .isInstanceOf(SetupException.class)
        .hasMessageContaining(PURCHASER_SETTING)
        .hasMessageNotContaining("mijikai-ai");
    assertThat(countOf("accounts.staff_member")).isZero();
  }

  private void seed() {
    new StaffSeeder(environment, staffMembers, passwordHasher, transaction).seed();
  }

  private Set<Role> rolesOf(String email) {
    return staffMembers.findByEmail(email).orElseThrow().roleSet();
  }
}
