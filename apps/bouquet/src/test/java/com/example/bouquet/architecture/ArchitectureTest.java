package com.example.bouquet.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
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
}
