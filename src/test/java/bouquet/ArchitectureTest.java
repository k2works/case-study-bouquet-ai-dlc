package bouquet;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaAccess.Predicates.target;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.assignableTo;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.properties.HasName.Predicates.name;
import static com.tngtech.archunit.core.domain.properties.HasOwner.Predicates.With.owner;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.library.Architectures;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u1")
@DisplayName("部品の頼り方と、画面の書き方（NFR3.4、NFR3.5、logical-components.md）")
class ArchitectureTest {
  private static final JavaClasses CLASSES =
      new ClassFileImporter()
          .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
          .importPackages("bouquet");

  @Test
  @DisplayName("部品は、決めた向きだけに頼る")
  void dependsInDecidedDirection() {
    Architectures.layeredArchitecture()
        .consideringOnlyDependenciesInLayers()
        .layer("staffweb")
        .definedBy("bouquet.staffweb..")
        .optionalLayer("cli")
        .definedBy("bouquet.cli..")
        .layer("accounts")
        .definedBy("bouquet.accounts..")
        .layer("catalog")
        .definedBy("bouquet.catalog..")
        .layer("stockplanning")
        .definedBy("bouquet.stockplanning..")
        .layer("operationlog")
        .definedBy("bouquet.operationlog..")
        .layer("shared")
        .definedBy("bouquet.shared..")
        .whereLayer("staffweb")
        .mayNotBeAccessedByAnyLayer()
        .whereLayer("cli")
        .mayNotBeAccessedByAnyLayer()
        .whereLayer("accounts")
        .mayOnlyBeAccessedByLayers("staffweb", "cli")
        .whereLayer("catalog")
        .mayOnlyBeAccessedByLayers("staffweb", "stockplanning")
        .whereLayer("stockplanning")
        .mayOnlyBeAccessedByLayers("staffweb", "cli")
        .whereLayer("operationlog")
        // 記録を足すのは業務の部品だけ。画面は、探して見るためだけに使う（S11）。
        // 在庫の廃棄、修正、使い始めの登録も、操作の記録を足す（BR20.1）。
        .mayOnlyBeAccessedByLayers("accounts", "catalog", "cli", "staffweb", "stockplanning")
        .whereLayer("shared")
        .mayNotAccessAnyLayer()
        .check(CLASSES);
  }

  @Test
  @Tag("u2")
  @DisplayName("画面は、操作の記録を足さず、探すことだけに使う（BR12.2）")
  void onlyReadsOperationLogInScreens() {
    noClasses()
        .that()
        .resideInAPackage("bouquet.staffweb..")
        .should()
        .callMethodWhere(
            target(owner(assignableTo("bouquet.operationlog.OperationLog")))
                .and(target(not(name("searchEntries")))))
        .check(CLASSES);
  }

  @Test
  @Tag("u2")
  @DisplayName("担当者の管理は、管理者だけの入口からだけ使う（BR11.1）")
  void managesStaffOnlyInAdminEntry() {
    classes()
        .that()
        .haveFullyQualifiedName("bouquet.accounts.StaffMembers")
        .should()
        .onlyHaveDependentClassesThat(
            resideInAPackage("bouquet.accounts..")
                .or(assignableTo("bouquet.staffweb.StaffMemberController")))
        .check(CLASSES);
  }

  @Test
  @Tag("u3")
  @DisplayName("在庫予定の計算は、Java の標準だけを使う")
  void keepsCalculationPure() {
    classes()
        .that()
        .resideInAPackage("bouquet.stockplanning.calculation")
        .should()
        .onlyDependOnClassesThat()
        .resideInAnyPackage("java..", "bouquet.stockplanning.calculation")
        .check(CLASSES);
  }

  @Test
  @DisplayName("表を読み書きする部品は、ほかの部品から使えない")
  void hidesStores() {
    classes().that().haveSimpleNameEndingWith("Store").should().bePackagePrivate().check(CLASSES);
  }

  @Test
  @DisplayName("時刻は、渡された時計だけから読む（NFR15.1）")
  void readsTimeFromClockOnly() {
    noClasses()
        .should()
        .callMethod(java.time.Instant.class, "now")
        .orShould()
        .callMethod(java.time.LocalDate.class, "now")
        .orShould()
        .callMethod(java.time.LocalDateTime.class, "now")
        .orShould()
        .callMethod(java.time.Clock.class, "systemDefaultZone")
        .check(CLASSES);
  }

  @Test
  @DisplayName("画面は、文字を無害にする書き方だけを使い、JavaScript を直接書かない")
  void keepsTemplatesSafe() throws IOException {
    for (var template : templates()) {
      assertThat(Files.readString(template))
          .as(template.toString())
          .doesNotContainPattern("th:utext|data-th-utext|\\[\\(")
          .doesNotContainPattern("(?i)<script(?![^>]*\\ssrc=)|<script[^>]*>\\s*\\S+\\s*</script>")
          .doesNotContainPattern("(?i)\\s(th:)?on[a-z]+=")
          .doesNotContainPattern("(?i)\\sstyle=|<style|javascript:");
    }
  }

  private static List<Path> templates() throws IOException {
    try (var files = Files.walk(Path.of("src/main/resources/templates"))) {
      var found = files.filter(file -> file.toString().endsWith(".html")).toList();
      assertThat(found).isNotEmpty();
      return found;
    }
  }
}
