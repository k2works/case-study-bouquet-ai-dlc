package com.bouquet.accounts.internal;

import com.bouquet.shared.Role;
import com.bouquet.shared.SetupException;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 開発用の初期データとして、スタッフ 4 人を作ります（BR7.1、BR7.2）。
 *
 * <p>{@code bouquet.seed-staff=true} を付けて起動したときだけ動きます。
 */
@Component
@ConditionalOnProperty(name = "bouquet.seed-staff", havingValue = "true")
class StaffSeeder implements ApplicationRunner {

  static final List<SeedStaff> SEED_STAFF =
      List.of(
          new SeedStaff(
              "例 全（全役割）",
              "staff-all@example.com",
              EnumSet.allOf(Role.class),
              "BOUQUET_STAFF_ALL_PASSWORD"),
          new SeedStaff(
              "例 受子（受注）",
              "order-clerk@example.com",
              Set.of(Role.ORDER_CLERK),
              "BOUQUET_STAFF_ORDER_CLERK_PASSWORD"),
          new SeedStaff(
              "例 仕入（仕入）",
              "purchaser@example.com",
              Set.of(Role.PURCHASER),
              "BOUQUET_STAFF_PURCHASER_PASSWORD"),
          new SeedStaff(
              "例 花子（花束）",
              "florist@example.com",
              Set.of(Role.FLORIST),
              "BOUQUET_STAFF_FLORIST_PASSWORD"));

  private final Environment environment;
  private final StaffMemberRepository staffMembers;
  private final PasswordHasher passwordHasher;
  private final TransactionTemplate transaction;

  StaffSeeder(
      Environment environment,
      StaffMemberRepository staffMembers,
      PasswordHasher passwordHasher,
      TransactionTemplate transaction) {
    this.environment = environment;
    this.staffMembers = staffMembers;
    this.passwordHasher = passwordHasher;
    this.transaction = transaction;
  }

  @Override
  public void run(ApplicationArguments args) {
    seed();
  }

  /** まだいない人だけを、1 回の保存で作ります。 */
  void seed() {
    requireDevelopmentOrTest();
    requirePasswords();
    transaction.executeWithoutResult(status -> SEED_STAFF.forEach(this::saveIfAbsent));
  }

  private void requireDevelopmentOrTest() {
    if (!environment.acceptsProfiles(Profiles.of("dev", "test"))) {
      throw new SetupException("初期データは、開発用（dev）かテスト用（test）の設定でだけ入れられます。何も作りませんでした。");
    }
  }

  private void requirePasswords() {
    List<String> badSettings =
        SEED_STAFF.stream()
            .map(SeedStaff::passwordSetting)
            .filter(
                setting -> PasswordRule.violationOf(environment.getProperty(setting)).isPresent())
            .toList();
    if (!badSettings.isEmpty()) {
      throw new SetupException(
          "初期データのパスワードの設定がないか、12 文字以上 128 文字以下ではありません。何も作りませんでした。設定の名前："
              + String.join("、", badSettings));
    }
  }

  private void saveIfAbsent(SeedStaff staff) {
    if (staffMembers.findByEmail(staff.email()).isEmpty()) {
      String password = environment.getRequiredProperty(staff.passwordSetting());
      staffMembers.save(
          StaffMember.withRoles(
              staff.name(), staff.email(), passwordHasher.hash(password), staff.roles()));
    }
  }

  /**
   * 初期データのスタッフ 1 人です。
   *
   * @param passwordSetting パスワードを読む設定の名前
   */
  record SeedStaff(String name, String email, Set<Role> roles, String passwordSetting) {}
}
