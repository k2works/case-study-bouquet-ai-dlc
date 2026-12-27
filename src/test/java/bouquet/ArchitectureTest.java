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
        .layer("web")
        .definedBy("bouquet.web..")
        .optionalLayer("customerweb")
        .definedBy("bouquet.customerweb..")
        .optionalLayer("ordering")
        .definedBy("bouquet.ordering..")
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
        .optionalLayer("purchasing")
        .definedBy("bouquet.purchasing..")
        .optionalLayer("privacy")
        .definedBy("bouquet.privacy..")
        .layer("shared")
        .definedBy("bouquet.shared..")
        .whereLayer("staffweb")
        .mayNotBeAccessedByAnyLayer()
        .whereLayer("cli")
        .mayNotBeAccessedByAnyLayer()
        .whereLayer("customerweb")
        .mayNotBeAccessedByAnyLayer()
        .whereLayer("web")
        // 共通の入口の部品。社内と得意先の画面から使われ、shared のほかには頼らない。
        .mayOnlyBeAccessedByLayers("staffweb", "customerweb")
        .whereLayer("web")
        .mayOnlyAccessLayers("shared")
        .whereLayer("ordering")
        // 受注は、画面と確認用の命令だけが使う。在庫予定、単品、得意先の部品は、受注に頼らない。
        .mayOnlyBeAccessedByLayers("staffweb", "customerweb", "cli", "privacy")
        .whereLayer("accounts")
        .mayOnlyBeAccessedByLayers("staffweb", "cli", "customerweb", "ordering", "privacy")
        .whereLayer("privacy")
        // U8: 個人情報の保護と控え。画面（担当者）と手元の命令だけが使う。得意先の画面は使わない。
        .mayOnlyBeAccessedByLayers("staffweb", "cli")
        .whereLayer("catalog")
        .mayOnlyBeAccessedByLayers(
            "staffweb", "stockplanning", "purchasing", "ordering", "customerweb", "privacy")
        .whereLayer("stockplanning")
        .mayOnlyBeAccessedByLayers("staffweb", "cli", "purchasing", "ordering")
        .whereLayer("purchasing")
        // 発注は、画面だけが使う。在庫予定、単品、操作の記録は、発注に頼らない。
        .mayOnlyBeAccessedByLayers("staffweb")
        .whereLayer("operationlog")
        // 記録を足すのは業務の部品だけ。画面は、探して見るためだけに使う（S11）。
        // 在庫の廃棄、修正、使い始めの登録、発注の操作も、操作の記録を足す（BR20.1、BR27.3）。
        // U6: 届け日の変更と取り消しも、操作の記録を足す（BR39.1）。受注の中では DeliveryChanges だけが使う（規則 9、10）。
        .mayOnlyBeAccessedByLayers(
            "accounts",
            "catalog",
            "cli",
            "staffweb",
            "stockplanning",
            "purchasing",
            "ordering",
            "privacy")
        .whereLayer("shared")
        .mayNotAccessAnyLayer()
        .check(CLASSES);
  }

  @Test
  @Tag("u5")
  @DisplayName("共通の入口の部品 web は、shared と標準の部品だけに頼る（規則 11）")
  void keepsWebIndependent() {
    classes()
        .that()
        .resideInAPackage("bouquet.web..")
        .should()
        .onlyDependOnClassesThat()
        .resideInAnyPackage(
            "bouquet.web..",
            "bouquet.shared..",
            "java..",
            "jakarta..",
            "org.springframework..",
            "org.slf4j..",
            "org.jspecify..",
            "org.apache.tomcat..")
        .check(CLASSES);
  }

  @Test
  @Tag("u5")
  @DisplayName("問い合わせの文字を読むのは、場所の許可の一覧と、長さだけを数える入荷の画面だけ（規則 5）")
  void readsQueryStringOnlyInSafeLocation() {
    noClasses()
        .that()
        .doNotHaveFullyQualifiedName("bouquet.web.SafeLocation")
        .and()
        .doNotHaveFullyQualifiedName("bouquet.staffweb.ReceiptController")
        .should()
        .callMethod(jakarta.servlet.http.HttpServletRequest.class, "getQueryString")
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
  @Tag("u4")
  @DisplayName("発注の計算は、Java の標準だけを使う")
  void keepsPurchaseCalculationPure() {
    classes()
        .that()
        .resideInAPackage("bouquet.purchasing.calculation")
        .should()
        .onlyDependOnClassesThat()
        .resideInAnyPackage("java..", "bouquet.purchasing.calculation")
        .check(CLASSES);
  }

  @Test
  @Tag("u4")
  @DisplayName("発注は、外へ送る部品（HTTP の呼び出し、メール）を使わず、仕入先へは何も送らない（BR21.8）")
  void purchasingSendsNothingOut() {
    noClasses()
        .that()
        .resideInAPackage("bouquet.purchasing..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            "java.net..",
            "org.springframework.web.client..",
            "org.springframework.web.reactive..",
            "org.springframework.mail..",
            "jakarta.mail..",
            "org.apache.hc..")
        .check(CLASSES);
  }

  @Test
  @Tag("u4")
  @DisplayName("発注の 4 つの書き込みは、取引を直接開かず、同時の門を通る runChangingStock から始める（BR27.2）")
  void purchasingChangesStockThroughTheGate() {
    noClasses()
        .that()
        .resideInAPackage("bouquet.purchasing..")
        .should()
        .callMethod(
            bouquet.shared.database.Transactions.class,
            "runInOneTransaction",
            bouquet.shared.Actor.class,
            java.util.function.Supplier.class)
        .orShould()
        .callMethod(
            bouquet.shared.database.Transactions.class,
            "runKeepingChanges",
            bouquet.shared.Actor.class,
            java.util.function.Supplier.class)
        .check(CLASSES);
  }

  @Test
  @Tag("u5")
  @DisplayName("受注の計算と、得意先の計算は、Java の標準だけを使う（規則 1）")
  void keepsOrderingCalculationPure() {
    classes()
        .that()
        .resideInAPackage("bouquet.ordering.calculation")
        .should()
        .onlyDependOnClassesThat()
        .resideInAnyPackage("java..", "bouquet.ordering.calculation")
        .check(CLASSES);
    classes()
        .that()
        .resideInAPackage("bouquet.accounts.calculation")
        .should()
        .onlyDependOnClassesThat()
        .resideInAnyPackage("java..", "bouquet.accounts.calculation")
        .check(CLASSES);
  }

  @Test
  @Tag("u5")
  @DisplayName("受注と得意先の画面は、外へ送る部品（HTTP の呼び出し、メール）を使わない（規則 2）")
  void orderingSendsNothingOut() {
    noClasses()
        .that()
        .resideInAnyPackage("bouquet.ordering..", "bouquet.customerweb..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            "java.net..",
            "org.springframework.web.client..",
            "org.springframework.web.reactive..",
            "org.springframework.mail..",
            "jakarta.mail..",
            "org.apache.hc..")
        .check(CLASSES);
  }

  @Test
  @Tag("u5")
  @DisplayName("注文の確定は、取引を直接開かず、確定の門（OrderGate）の中で runChangingStock から始める（規則 3）")
  void confirmationGoesThroughTheGate() {
    noClasses()
        .that()
        .haveSimpleName("OrderConfirmation")
        .should()
        .callMethod(
            bouquet.shared.database.Transactions.class,
            "runInOneTransaction",
            bouquet.shared.Actor.class,
            java.util.function.Supplier.class)
        .orShould()
        .callMethod(
            bouquet.shared.database.Transactions.class,
            "runKeepingChanges",
            bouquet.shared.Actor.class,
            java.util.function.Supplier.class)
        .check(CLASSES);
    classes()
        .that()
        .haveSimpleName("OrderConfirmation")
        .should()
        .dependOnClassesThat()
        .haveSimpleName("OrderGate")
        .andShould()
        .callMethod(
            bouquet.shared.database.Transactions.class,
            "runChangingStock",
            bouquet.shared.Actor.class,
            java.util.function.Supplier.class)
        .check(CLASSES);
  }

  @Test
  @Tag("u5")
  @DisplayName("下書き、履歴、検索は、在庫予定に頼らない（規則 4）")
  void draftsAndSearchDoNotUseStockPlanning() {
    noClasses()
        .that()
        .haveSimpleName("OrderDrafts")
        .or()
        .haveSimpleName("OrderDraftStore")
        .or()
        .haveSimpleName("OrderSearch")
        .or()
        .haveSimpleName("OrderStore")
        .should()
        .dependOnClassesThat()
        .resideInAPackage("bouquet.stockplanning..")
        .check(CLASSES);
  }

  @Test
  @Tag("u5")
  @DisplayName(
      "確認用のデータの操作は受注に頼らず、操作の記録を足すのは、受注では DeliveryChanges だけ（規則 9、10。U6 で DeliveryChanges を例外にした）")
  void keepsCheckDataAndOperationLogApart() {
    noClasses()
        .that()
        .haveSimpleName("CheckData")
        .should()
        .dependOnClassesThat()
        .resideInAPackage("bouquet.ordering..")
        .check(CLASSES);
    noClasses()
        .that()
        .resideInAnyPackage("bouquet.ordering..", "bouquet.customerweb..")
        .and()
        .doNotHaveFullyQualifiedName("bouquet.ordering.DeliveryChanges")
        // U7: 結束、出荷、出荷できずも、操作の記録を足す（BR40.4、BR41.1、BR42.1）。
        .and()
        .doNotHaveFullyQualifiedName("bouquet.ordering.Bundling")
        .and()
        .doNotHaveFullyQualifiedName("bouquet.ordering.Shipping")
        .and()
        .doNotHaveFullyQualifiedName("bouquet.ordering.CouldNotShipping")
        .should()
        .dependOnClassesThat()
        .resideInAPackage("bouquet.operationlog..")
        .check(CLASSES);
  }

  @Test
  @Tag("u7")
  @DisplayName("結束と出荷できずは、共通の門（runChangingStock）で始め、単品を押さえる。出荷は確定の門を使わない（U7）")
  void bundlingGoesThroughTheCommonGate() {
    classes()
        .that()
        .haveFullyQualifiedName("bouquet.ordering.Bundling")
        .or()
        .haveFullyQualifiedName("bouquet.ordering.CouldNotShipping")
        .should()
        .callMethod(
            bouquet.shared.database.Transactions.class,
            "runChangingStock",
            bouquet.shared.Actor.class,
            java.util.function.Supplier.class)
        .andShould()
        .callMethod(bouquet.catalog.Catalog.class, "lockItems", java.util.Collection.class)
        .check(CLASSES);
    noClasses()
        .that()
        .haveFullyQualifiedName("bouquet.ordering.Bundling")
        .or()
        .haveFullyQualifiedName("bouquet.ordering.Shipping")
        .or()
        .haveFullyQualifiedName("bouquet.ordering.CouldNotShipping")
        .should()
        .dependOnClassesThat()
        .haveSimpleName("OrderGate")
        .check(CLASSES);
  }

  @Test
  @Tag("u7")
  @DisplayName("得意先の画面は結束と出荷の入口と型を使わない。入荷分の消費は結束だけが呼ぶ。受注の型は結束の型に頼らない（U7）")
  void bundlingStaysInsideStaffSide() {
    noClasses()
        .that()
        .resideInAPackage("bouquet.customerweb..")
        .should()
        .dependOnClassesThat()
        .haveSimpleName("BundlingTarget")
        .orShould()
        .dependOnClassesThat()
        .haveSimpleName("BundlingInstruction")
        .orShould()
        .dependOnClassesThat()
        .haveSimpleName("ShipmentSummary")
        .orShould()
        .dependOnClassesThat()
        .haveSimpleName("UnrecordedShipment")
        .orShould()
        .dependOnClassesThat()
        .haveSimpleName("BundlingGap")
        .orShould()
        .callMethod(
            bouquet.stockplanning.StockPlanning.class, "planLotAllocation", java.util.List.class)
        .orShould()
        .callMethod(
            bouquet.stockplanning.StockPlanning.class,
            "consumeLotsForBundling",
            bouquet.shared.Actor.class,
            String.class,
            java.util.List.class)
        .check(CLASSES);
    noClasses()
        .that()
        .haveFullyQualifiedName("bouquet.ordering.CouldNotShipping")
        .or()
        .haveFullyQualifiedName("bouquet.ordering.Shipping")
        .should()
        .dependOnClassesThat()
        .haveSimpleName("BundlingLane")
        .check(CLASSES);
    noClasses()
        .that()
        .doNotHaveFullyQualifiedName("bouquet.ordering.Bundling")
        .and()
        .doNotHaveFullyQualifiedName("bouquet.stockplanning.StockPlanning")
        .should()
        .callMethod(
            bouquet.stockplanning.StockPlanning.class,
            "consumeLotsForBundling",
            bouquet.shared.Actor.class,
            String.class,
            java.util.List.class)
        .check(CLASSES);
    noClasses()
        .that()
        .haveFullyQualifiedName("bouquet.ordering.Order")
        .should()
        .dependOnClassesThat()
        .haveSimpleName("Bundling")
        .orShould()
        .dependOnClassesThat()
        .haveSimpleName("Shipping")
        .orShould()
        .dependOnClassesThat()
        .haveSimpleName("CouldNotShipping")
        .orShould()
        .dependOnClassesThat()
        .haveSimpleName("BundlingReader")
        .orShould()
        .dependOnClassesThat()
        .haveSimpleName("ShipmentSummary")
        .check(CLASSES);
  }

  @Test
  @Tag("u7")
  @DisplayName("出荷は共通の門と単品の押さえを使わない。結束指示などの読み取りは、書き込みの取引を開始せず、単品を押さえない（U7）")
  void shippingAndReadingStayLight() {
    noClasses()
        .that()
        .haveFullyQualifiedName("bouquet.ordering.Shipping")
        .should()
        .callMethod(
            bouquet.shared.database.Transactions.class,
            "runChangingStock",
            bouquet.shared.Actor.class,
            java.util.function.Supplier.class)
        .orShould()
        .callMethod(bouquet.catalog.Catalog.class, "lockItems", java.util.Collection.class)
        .check(CLASSES);
    noClasses()
        .that()
        .haveFullyQualifiedName("bouquet.ordering.BundlingReader")
        .should()
        .callMethod(
            bouquet.shared.database.Transactions.class,
            "runChangingStock",
            bouquet.shared.Actor.class,
            java.util.function.Supplier.class)
        .orShould()
        .callMethod(
            bouquet.shared.database.Transactions.class,
            "runInOneTransaction",
            bouquet.shared.Actor.class,
            java.util.function.Supplier.class)
        .orShould()
        .callMethod(
            bouquet.shared.database.Transactions.class,
            "runKeepingChanges",
            bouquet.shared.Actor.class,
            java.util.function.Supplier.class)
        .orShould()
        .callMethod(bouquet.catalog.Catalog.class, "lockItems", java.util.Collection.class)
        .orShould()
        .dependOnClassesThat()
        .haveSimpleName("OrderGate")
        .check(CLASSES);
  }

  @Test
  @Tag("u6")
  @DisplayName("届け日の変更と取り消しは、確定の門と取引の直接の開始を使わず、共通の門（runChangingStock）で始め、単品を押さえる（U6 の規則 1）")
  void changesGoThroughTheCommonGate() {
    noClasses()
        .that()
        .haveFullyQualifiedName("bouquet.ordering.DeliveryChanges")
        .should()
        .dependOnClassesThat()
        .haveSimpleName("OrderGate")
        .orShould()
        .callMethod(
            bouquet.shared.database.Transactions.class,
            "runInOneTransaction",
            bouquet.shared.Actor.class,
            java.util.function.Supplier.class)
        .orShould()
        .callMethod(
            bouquet.shared.database.Transactions.class,
            "runKeepingChanges",
            bouquet.shared.Actor.class,
            java.util.function.Supplier.class)
        .check(CLASSES);
    classes()
        .that()
        .haveFullyQualifiedName("bouquet.ordering.DeliveryChanges")
        .should()
        .callMethod(
            bouquet.shared.database.Transactions.class,
            "runChangingStock",
            bouquet.shared.Actor.class,
            java.util.function.Supplier.class)
        .andShould()
        .callMethod(bouquet.catalog.Catalog.class, "lockItems", java.util.Collection.class)
        .check(CLASSES);
  }

  @Test
  @Tag("u6")
  @DisplayName("確かめと近い日の案内は、書き込みの取引と確定の門を使わず、暦の門の中で読むだけ（U6 の規則 2）")
  void checksOnlyRead() {
    noClasses()
        .that()
        .haveSimpleName("DeliveryChangeReader")
        .should()
        .dependOnClassesThat()
        .haveSimpleName("OrderGate")
        .orShould()
        .callMethod(
            bouquet.shared.database.Transactions.class,
            "runChangingStock",
            bouquet.shared.Actor.class,
            java.util.function.Supplier.class)
        .orShould()
        .callMethod(
            bouquet.shared.database.Transactions.class,
            "runInOneTransaction",
            bouquet.shared.Actor.class,
            java.util.function.Supplier.class)
        .orShould()
        .dependOnClassesThat()
        .resideInAPackage("bouquet.operationlog..")
        .check(CLASSES);
    classes()
        .that()
        .haveSimpleName("DeliveryChangeReader")
        .should()
        .dependOnClassesThat()
        .haveSimpleName("CalendarGate")
        .check(CLASSES);
  }

  @Test
  @Tag("u6")
  @DisplayName("履歴の保存は、変更の取引と受注の入口だけが使い、画面や命令は直接使わない（U6 の規則 3）")
  void historyStoreStaysInside() {
    noClasses()
        .that()
        .doNotHaveFullyQualifiedName("bouquet.ordering.DeliveryChanges")
        .and()
        .doNotHaveFullyQualifiedName("bouquet.ordering.Ordering")
        .and()
        .doNotHaveFullyQualifiedName("bouquet.ordering.DeliveryChangeStore")
        .should()
        .dependOnClassesThat()
        .haveFullyQualifiedName("bouquet.ordering.DeliveryChangeStore")
        .check(CLASSES);
  }

  @Test
  @Tag("u4")
  @DisplayName("パッケージの間に輪がない")
  void hasNoPackageCycles() {
    com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices()
        .matching("bouquet.(*)..")
        .should()
        .beFreeOfCycles()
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

  @Test
  @Tag("u8")
  @DisplayName("privacy の外へ公開する型は、入口と結果の型だけ（BR52.2）")
  void privacyPublishesOnlyEntriesAndResults() {
    var published =
        CLASSES.stream()
            .filter(type -> type.getPackageName().equals("bouquet.privacy"))
            .filter(type ->
                type.getModifiers().contains(com.tngtech.archunit.core.domain.JavaModifier.PUBLIC))
            .filter(type -> type.getEnclosingClass().isEmpty())
            .map(type -> type.getSimpleName())
            .toList();

    assertThat(published)
        .containsExactlyInAnyOrder(
            "PrivacyProtection",
            "ErasureOutcome",
            "ErasurePreview",
            "StalledErasureRow",
            "Resumption",
            "RetentionCounts",
            "RestoreReport",
            "ReconciliationCheck",
            "RestoreImportReport",
            "StatusMain");
  }

  @Test
  @Tag("u8")
  @DisplayName("止まった求めの続き、期限の消去などの専用の入口は、privacy と手元の命令だけが呼ぶ。画面は呼ばない（BR52.2）")
  void dedicatedEntriesAreNotCalledFromScreens() {
    noClasses()
        .that()
        .resideOutsideOfPackages("bouquet.privacy..", "bouquet.cli..")
        .should()
        .callMethodWhere(
            target(owner(assignableTo("bouquet.privacy.PrivacyProtection")))
                .and(
                    target(
                        name("resumeStalledRequests")
                            .or(name("runRetention"))
                            .or(name("runDaily"))
                            .or(name("restoreImport"))
                            .or(name("redoAfterRestore")))))
        .check(CLASSES);
  }

  @Test
  @Tag("u8")
  @DisplayName("得意先の画面と共通の入口は、個人情報の保護の部品を使わない（NFR3.44）")
  void customerSideDoesNotUsePrivacy() {
    noClasses()
        .that()
        .resideInAnyPackage("bouquet.customerweb..", "bouquet.web..")
        .should()
        .dependOnClassesThat()
        .resideInAPackage("bouquet.privacy..")
        .check(CLASSES);
  }

  @Test
  @Tag("u8")
  @DisplayName("休止、全員のログアウト、個人情報を消す働きの呼び元は privacy だけ（BR52.2）")
  void destructiveEntriesAreCalledOnlyFromPrivacy() {
    noClasses()
        .that()
        .resideOutsideOfPackages(
            "bouquet.privacy..",
            "bouquet.accounts..",
            "bouquet.ordering..",
            "bouquet.operationlog..")
        .should()
        .callMethodWhere(
            target(owner(assignableTo("bouquet.accounts.Accounts")))
                .and(
                    target(
                        name("suspendService")
                            .or(name("resumeService"))
                            .or(name("endAllSessions")))))
        .orShould()
        .callMethodWhere(
            target(owner(assignableTo("bouquet.accounts.CustomerAccounts")))
                .and(
                    target(
                        name("anonymizeCustomer")
                            .or(name("suspendCustomer"))
                            .or(name("resumeCustomer")))))
        .orShould()
        .callMethodWhere(
            target(owner(assignableTo("bouquet.ordering.Ordering")))
                .and(
                    target(
                        name("anonymizeExpiredOrders")
                            .or(name("anonymizeOrdersOfCustomer"))
                            .or(name("advanceOrderNumberTo")))))
        .orShould()
        .callMethodWhere(
            target(owner(assignableTo("bouquet.operationlog.OperationLog")))
                .and(target(name("anonymizeEntries"))))
        .check(CLASSES);
    // 同じ名前の働きを、持ち主の部品の外から呼ぶ道（画面、手元の命令）がないこと。
    noClasses()
        .that()
        .resideInAnyPackage(
            "bouquet.staffweb..", "bouquet.customerweb..", "bouquet.web..", "bouquet.cli..")
        .should()
        .callMethodWhere(
            target(owner(assignableTo("bouquet.accounts.CustomerAccounts")))
                .and(target(name("anonymizeCustomer").or(name("suspendCustomer")))))
        .check(CLASSES);
  }

  @Test
  @Tag("u8")
  @DisplayName("時計と起動で動く仕事は、決めた一覧のとおり。一覧にない仕事が増えたら失敗する（BR48.1）")
  void timerAndStartupJobsAreListed() {
    var found = new java.util.TreeSet<String>();
    // bouquet.demo は、プロファイル demo（デモ環境）のときだけ作られる。通常の起動と休止の扱いには関わらないため、数えない。
    CLASSES.stream()
        .filter(type -> !type.getPackageName().equals("bouquet.demo"))
        .forEach(type -> {
          type.getMethods().stream()
              .filter(method ->
                  method.isAnnotatedWith("org.springframework.scheduling.annotation.Scheduled")
                      || method.isAnnotatedWith("org.springframework.context.event.EventListener"))
              .forEach(method -> found.add(type.getSimpleName() + "." + method.getName()));
          if (type.isAssignableTo("org.springframework.context.SmartLifecycle")
              || type.isAssignableTo("org.springframework.beans.factory.SmartInitializingSingleton")
              || type.isAssignableTo("org.springframework.boot.ApplicationRunner")
              || type.isAssignableTo("org.springframework.boot.CommandLineRunner")) {
            found.add(type.getSimpleName() + "#lifecycle");
          }
          type.getMethods().stream()
              .filter(method -> method.isAnnotatedWith("jakarta.annotation.PostConstruct"))
              .forEach(method -> found.add(type.getSimpleName() + "." + method.getName()));
        });
    // 休止の間に保存場所へ触れてよいのは ServiceFlagInitializer だけ。ほかは飛ばすか、保存場所を使わない。
    assertThat(found)
        .containsExactlyInAnyOrder(
            "ApplicationLog#lifecycle",
            "ApplicationLog.beginStop",
            "ApplicationLog.logStart",
            "DailyRunner.scheduled",
            "DailyRunner.catchUp",
            "OrderNotices.register",
            "PhotoMaintenance.cleanUp",
            "PhotoMaintenance.prepareDirectory",
            "PurchaseNotices.register",
            "ServiceFlagInitializer#lifecycle",
            "ShipmentNotices.register",
            "StockNotices.register");
  }

  private static List<Path> templates() throws IOException {
    try (var files = Files.walk(Path.of("src/main/resources/templates"))) {
      var found = files.filter(file -> file.toString().endsWith(".html")).toList();
      assertThat(found).isNotEmpty();
      return found;
    }
  }
}
