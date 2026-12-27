package com.example.bouquet.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * アーキテクチャテスト（ADR-0004、ドメインモデル第 4 章）。常にグリーンに保つ。
 */
@AnalyzeClasses(packages = "com.example.bouquet", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule ドメインはアダプターに依存しない = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAPackage("..adapter..");

    @ArchTest
    static final ArchRule ドメインはアプリケーションに依存しない = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAPackage("..application..");

    @ArchTest
    static final ArchRule ドメインはSpringとMyBatisに依存しない = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "org.apache.ibatis..",
                    "org.mybatis..", "jakarta..");

    @ArchTest
    static final ArchRule アプリケーションはアダプターに依存しない = noClasses()
            .that().resideInAPackage("..application..")
            .should().dependOnClassesThat().resideInAPackage("..adapter..");

    @ArchTest
    static final ArchRule 永続化のアダプターは画面のアダプターに依存しない = noClasses()
            .that().resideInAPackage("..adapter.persistence..")
            .should().dependOnClassesThat().resideInAPackage("..adapter.web..");

    @ArchTest
    static final ArchRule サービスはアプリケーションの層にある = classes()
            .that().areAnnotatedWith(org.springframework.stereotype.Service.class)
            .should().resideInAPackage("..application..");

    @ArchTest
    static final ArchRule アプリケーションの層のクラスはサービスである = classes()
            .that().resideInAPackage("..application..")
            .and().areTopLevelClasses()
            .should().beAnnotatedWith(org.springframework.stereotype.Service.class);

    @ArchTest
    static final ArchRule コントローラーは画面のアダプターにある = classes()
            .that().areAnnotatedWith(org.springframework.stereotype.Controller.class)
            .should().resideInAPackage("..adapter.web..");

    @ArchTest
    static final ArchRule リポジトリの実装は永続化のアダプターにある = classes()
            .that().areAnnotatedWith(org.springframework.stereotype.Repository.class)
            .should().resideInAPackage("..adapter.persistence..");

    @ArchTest
    static final ArchRule ドメインの集約ルートと値オブジェクトは役割を宣言する = classes()
            .that().resideInAPackage("..domain.model..")
            .and().areTopLevelClasses()
            .and().haveSimpleNameNotEndingWith("Repository")
            .and().haveSimpleNameNotEndingWith("Violation")
            .and().areNotInterfaces()
            .and().doNotHaveSimpleName("package-info")
            .should().beAnnotatedWith(org.jmolecules.ddd.annotation.AggregateRoot.class)
            .orShould().beAnnotatedWith(org.jmolecules.ddd.annotation.ValueObject.class)
            .orShould().beAnnotatedWith(org.jmolecules.ddd.annotation.Entity.class)
            .orShould().beAnnotatedWith(org.jmolecules.ddd.annotation.Service.class);

    // ---- ヘキサゴナルの宣言（jMolecules）と配置の一致 ----

    @ArchTest
    static final ArchRule 入口のポートはアプリケーションにある = classes()
            .that().areAnnotatedWith(org.jmolecules.architecture.hexagonal.PrimaryPort.class)
            .should().resideInAPackage("..application..");

    @ArchTest
    static final ArchRule 出口のポートはドメインにある = classes()
            .that().areAnnotatedWith(org.jmolecules.architecture.hexagonal.SecondaryPort.class)
            .should().resideInAPackage("..domain.model..");

    @ArchTest
    static final ArchRule 入口のアダプターは画面のアダプターにある = classes()
            .that().areAnnotatedWith(org.jmolecules.architecture.hexagonal.PrimaryAdapter.class)
            .should().resideInAPackage("..adapter.web..");

    @ArchTest
    static final ArchRule 出口のアダプターは永続化のアダプターにある = classes()
            .that().areAnnotatedWith(org.jmolecules.architecture.hexagonal.SecondaryAdapter.class)
            .should().resideInAPackage("..adapter.persistence..");

    @ArchTest
    static final ArchRule 入口のアダプターは出口のアダプターを使わない = noClasses()
            .that().areAnnotatedWith(org.jmolecules.architecture.hexagonal.PrimaryAdapter.class)
            .should().dependOnClassesThat().areAnnotatedWith(org.jmolecules.architecture.hexagonal.SecondaryAdapter.class);

    // ---- Unit の依存の向き（依存 DAG: catalog → stock → procurement。逆行しない。ADR-0004） ----

    @ArchTest
    static final ArchRule unit_catalogは在庫と発注に依存しない = noClasses()
            .that().resideInAPackage("com.example.bouquet.catalog..")
            .should().dependOnClassesThat().resideInAnyPackage("com.example.bouquet.stock..",
                    "com.example.bouquet.procurement..");

    @ArchTest
    static final ArchRule unit_stockはカタログの契約だけを使い_発注に依存しない = noClasses()
            .that().resideInAPackage("com.example.bouquet.stock..")
            .should().dependOnClassesThat().resideInAnyPackage("com.example.bouquet.catalog.domain..",
                    "com.example.bouquet.catalog.adapter..", "com.example.bouquet.procurement..");

    @ArchTest
    static final ArchRule unit_procurementはカタログと在庫の契約だけを使う = noClasses()
            .that().resideInAPackage("com.example.bouquet.procurement..")
            .should().dependOnClassesThat().resideInAnyPackage("com.example.bouquet.catalog.domain..",
                    "com.example.bouquet.catalog.adapter..", "com.example.bouquet.stock.domain..",
                    "com.example.bouquet.stock.adapter..");

    // ---- Bolt 3 の Unit（account・customer・order）の依存の向き（ADR-0004、ADR-0007。H4） ----

    @ArchTest
    static final ArchRule unit_accountは他のUnitに依存しない = noClasses()
            .that().resideInAPackage("com.example.bouquet.account..")
            .should().dependOnClassesThat().resideInAnyPackage("com.example.bouquet.catalog..",
                    "com.example.bouquet.stock..", "com.example.bouquet.procurement..",
                    "com.example.bouquet.customer..", "com.example.bouquet.order..");

    @ArchTest
    static final ArchRule unit_customerはアカウントの契約だけを使い_他のUnitに依存しない = noClasses()
            .that().resideInAPackage("com.example.bouquet.customer..")
            .should().dependOnClassesThat().resideInAnyPackage("com.example.bouquet.account.domain..",
                    "com.example.bouquet.account.adapter..", "com.example.bouquet.catalog..",
                    "com.example.bouquet.stock..", "com.example.bouquet.procurement..",
                    "com.example.bouquet.order..");

    @ArchTest
    static final ArchRule unit_orderは他のUnitの契約だけを使う = noClasses()
            .that().resideInAPackage("com.example.bouquet.order..")
            .should().dependOnClassesThat().resideInAnyPackage("com.example.bouquet.catalog.domain..",
                    "com.example.bouquet.catalog.adapter..", "com.example.bouquet.stock.domain..",
                    "com.example.bouquet.stock.adapter..", "com.example.bouquet.customer.domain..",
                    "com.example.bouquet.customer.adapter..", "com.example.bouquet.account..",
                    "com.example.bouquet.procurement..");

    @ArchTest
    static final ArchRule 下流のUnitは受注_得意先_アカウントに依存しない = noClasses()
            .that().resideInAnyPackage("com.example.bouquet.catalog..", "com.example.bouquet.stock..",
                    "com.example.bouquet.procurement..")
            .should().dependOnClassesThat().resideInAnyPackage("com.example.bouquet.order..",
                    "com.example.bouquet.customer..", "com.example.bouquet.account..")
            .because("依存 DAG は catalog → stock → procurement と、order → catalog・stock・customer、customer → account。逆行しない");

    @ArchTest
    static final ArchRule ドメインは他のUnitのドメインに依存しない = noClasses()
            .that().resideInAPackage("com.example.bouquet.order.domain..")
            .should().dependOnClassesThat().resideInAnyPackage("com.example.bouquet.catalog..",
                    "com.example.bouquet.stock..", "com.example.bouquet.customer..", "com.example.bouquet.account..",
                    "com.example.bouquet.procurement..")
            .because("受注のドメインは、他の Unit の型を知らない。値（ID・数量）だけで受け取る");

    // ---- Bolt 4 の Unit（shipping）の依存の向き（ADR-0004。shipping → order・stock。逆行しない） ----

    @ArchTest
    static final ArchRule unit_shippingは受注と在庫の契約だけを使う = noClasses()
            .that().resideInAPackage("com.example.bouquet.shipping..")
            .should().dependOnClassesThat().resideInAnyPackage("com.example.bouquet.catalog..",
                    "com.example.bouquet.order.domain..", "com.example.bouquet.order.adapter..",
                    "com.example.bouquet.stock.domain..", "com.example.bouquet.stock.adapter..",
                    "com.example.bouquet.customer..", "com.example.bouquet.account.domain..",
                    "com.example.bouquet.procurement..");

    @ArchTest
    static final ArchRule 受注と在庫は出荷に依存しない = noClasses()
            .that().resideInAnyPackage("com.example.bouquet.order..", "com.example.bouquet.stock..",
                    "com.example.bouquet.catalog..", "com.example.bouquet.procurement..",
                    "com.example.bouquet.customer..", "com.example.bouquet.account..")
            .should().dependOnClassesThat().resideInAPackage("com.example.bouquet.shipping..")
            .because("依存 DAG は shipping → order・stock。受注と在庫は、出荷を知らない");

    @ArchTest
    static final ArchRule 出荷のドメインは他のUnitに依存しない = noClasses()
            .that().resideInAPackage("com.example.bouquet.shipping.domain..")
            .should().dependOnClassesThat().resideInAnyPackage("com.example.bouquet.order..",
                    "com.example.bouquet.stock..", "com.example.bouquet.catalog..", "com.example.bouquet.customer..",
                    "com.example.bouquet.account..", "com.example.bouquet.procurement..")
            .because("出荷のドメインは、他の Unit の型を知らない。値（受注 ID・日付）だけで持つ");

    @ArchTest
    static final ArchRule 出荷の消し込みを呼ぶのは出荷のサービスだけ = noClasses()
            .that().resideOutsideOfPackages("..shipping.application..", "..stock..")
            .should().callMethod(com.example.bouquet.stock.application.StockService.class,
                    "consume", long.class, java.util.List.class)
            .because("在庫の消し込みは出荷の登録と同じトランザクションで行う。出荷のサービスを通してだけ呼ぶ（ADR-0003）");

    @ArchTest
    static final ArchRule 受注を出荷済にするのは出荷のサービスだけ = noClasses()
            .that().resideOutsideOfPackages("..shipping.application..", "..order.application..")
            .should().callMethod(com.example.bouquet.order.application.OrderService.class, "markShipped", long.class)
            .because("受注の出荷済への更新は、在庫の消し込み・出荷の実績と同じトランザクションで行う。出荷のサービスを通してだけ呼ぶ");

    // ---- Bolt 7 の Unit（datechange）の依存の向き（ADR-0010。datechange → order・stock・customer。逆行しない） ----

    @ArchTest
    static final ArchRule unit_datechangeは受注と在庫と得意先の契約だけを使う = noClasses()
            .that().resideInAPackage("com.example.bouquet.datechange..")
            .should().dependOnClassesThat().resideInAnyPackage("com.example.bouquet.catalog..",
                    "com.example.bouquet.order.domain..", "com.example.bouquet.order.adapter..",
                    "com.example.bouquet.stock.adapter..", "com.example.bouquet.customer.domain..",
                    "com.example.bouquet.customer.adapter..", "com.example.bouquet.account..",
                    "com.example.bouquet.procurement..", "com.example.bouquet.shipping..")
            .because("届け日の変更は、他の Unit の応用層（サービス）の契約だけを使う。判断の画面が読む在庫推移の値の型（stock.domain.model.simulation）は例外として読む");

    @ArchTest
    static final ArchRule unit_datechangeは在庫のドメインのうち推移の値の型だけを読む = noClasses()
            .that().resideInAPackage("com.example.bouquet.datechange..")
            .should().dependOnClassesThat(
                    com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage("com.example.bouquet.stock.domain..")
                            .and(com.tngtech.archunit.base.DescribedPredicate.not(
                                    com.tngtech.archunit.core.domain.JavaClass.Predicates
                                            .resideInAPackage("com.example.bouquet.stock.domain.model.simulation.."))))
            .because("在庫のドメインのうち、読んでよいのは判断の画面が使う推移の値の型（simulation）だけ。ほかは在庫のサービスの契約を通す");

    @ArchTest
    static final ArchRule 他のUnitは届け日の変更に依存しない = noClasses()
            .that().resideInAnyPackage("com.example.bouquet.order..", "com.example.bouquet.stock..",
                    "com.example.bouquet.catalog..", "com.example.bouquet.procurement..",
                    "com.example.bouquet.customer..", "com.example.bouquet.account..",
                    "com.example.bouquet.shipping..")
            .should().dependOnClassesThat().resideInAPackage("com.example.bouquet.datechange..")
            .because("依存 DAG は datechange → order・stock・customer。受注の画面に結果を示すのは、datechange の画面部品をテンプレートが差し込む形で行い、Java では依存しない（B1）");

    @ArchTest
    static final ArchRule 届け日の変更のドメインは他のUnitに依存しない = noClasses()
            .that().resideInAPackage("com.example.bouquet.datechange.domain..")
            .should().dependOnClassesThat().resideInAnyPackage("com.example.bouquet.order..",
                    "com.example.bouquet.stock..", "com.example.bouquet.catalog..", "com.example.bouquet.customer..",
                    "com.example.bouquet.account..", "com.example.bouquet.procurement..",
                    "com.example.bouquet.shipping..")
            .because("届け日の変更のドメインは、他の Unit の型を知らない。値（受注 ID・日付）だけで持つ");

    @ArchTest
    static final ArchRule 届け日の変更の確定で受注を変えるのは届け日の変更のサービスだけ = noClasses()
            .that().resideOutsideOfPackages("..datechange.application..", "..order.application..")
            .should().callMethod(com.example.bouquet.order.application.OrderService.class, "changeDeliveryDate",
                    long.class, java.time.LocalDate.class)
            .because("受注の届け日の更新は、在庫の移動・申込の確定と同じトランザクションで行う。届け日の変更のサービスを通してだけ呼ぶ（ADR-0010）");

    @ArchTest
    static final ArchRule 確保の移動を呼ぶのは届け日の変更のサービスだけ = noClasses()
            .that().resideOutsideOfPackages("..datechange.application..", "..stock.application..")
            .should().callMethod(com.example.bouquet.stock.application.StockService.class, "move", long.class,
                    java.time.LocalDate.class, java.util.List.class)
            .because("確保の移動は、受注の届け日の更新と同じトランザクションで行う。届け日の変更のサービスを通してだけ呼ぶ（ADR-0010）");

    // ---- 自動発注しない（BR-08。P9） ----

    @ArchTest
    static final ArchRule 定期実行を使わない = noMethods()
            .should().beAnnotatedWith(org.springframework.scheduling.annotation.Scheduled.class)
            .because("発注は人の判断で行う。システムが定期的に発注を作らない（BR-08）");

    @ArchTest
    static final ArchRule 定期実行を有効にしない = noClasses()
            .should().beAnnotatedWith(org.springframework.scheduling.annotation.EnableScheduling.class)
            .because("発注は人の判断で行う。システムが定期的に発注を作らない（BR-08）");

    @ArchTest
    static final ArchRule 発注の登録を呼ぶのは発注のサービスだけ = noClasses()
            .that().resideOutsideOfPackages("..procurement.application..", "..procurement.domain..")
            .should().callMethod(com.example.bouquet.procurement.domain.model.purchaseorder.PurchaseOrder.class,
                    "place", long.class, long.class, int.class, java.time.LocalDate.class, java.time.LocalDate.class,
                    com.example.bouquet.procurement.domain.model.purchaseorder.OrderTerms.class)
            .because("発注の登録は、人の操作の入口（画面）から、発注のサービスを通してだけ行う（BR-08）");

    @ArchTest
    static final ArchRule 発注のサービスの登録を呼ぶのは画面だけ = noClasses()
            .that().resideOutsideOfPackages("..procurement.adapter.web..", "..procurement.application..",
                    "com.example.bouquet.demo..")
            .should().callMethod(com.example.bouquet.procurement.application.ProcurementService.class,
                    "place", long.class, long.class, int.class, java.time.LocalDate.class)
            .because("発注の登録は、人の操作の入口（画面）だけが呼ぶ（BR-08）。例外は、開発・デモ環境の初期データの登録（demo。prod では起動を止める）");
}
