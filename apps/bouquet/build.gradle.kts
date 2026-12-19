import org.springframework.boot.gradle.plugin.SpringBootPlugin

buildscript {
    configurations.classpath {
        resolutionStrategy.activateDependencyLocking()
    }
}

plugins {
    java
    jacoco
    checkstyle
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spotless)
}

group = "com.bouquet"
version = "0.1.0"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(libs.versions.java.get())
    }
}

// 画面からの通しのテスト。データベースの用意などの部品は、src/test のものを使います
val e2eTest: SourceSet = sourceSets.create("e2eTest") {
    compileClasspath += sourceSets.main.get().output + sourceSets.test.get().output
    runtimeClasspath += sourceSets.main.get().output + sourceSets.test.get().output
}

configurations[e2eTest.implementationConfigurationName].extendsFrom(configurations.testImplementation.get())
configurations[e2eTest.runtimeOnlyConfigurationName].extendsFrom(configurations.testRuntimeOnly.get())

dependencyLocking {
    lockAllConfigurations()
}

dependencies {
    implementation(platform(SpringBootPlugin.BOM_COORDINATES))
    implementation(platform(libs.spring.modulith.bom))
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.thymeleaf)
    implementation(libs.spring.boot.starter.security)
    implementation(libs.spring.boot.starter.data.jdbc)
    implementation(libs.spring.boot.starter.flyway)
    implementation(libs.postgresql)
    implementation(libs.spring.modulith.api)
    runtimeOnly(libs.flyway.database.postgresql)
    runtimeOnly(libs.bouncycastle.provider)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.modulith.starter.test)
    testImplementation(libs.testcontainers.postgresql)
    testRuntimeOnly(libs.junit.platform.launcher)

    "e2eTestImplementation"(libs.playwright)
    "e2eTestImplementation"(libs.axe.playwright)
}

// ---- 検査：警告 0 件、形の統一、書き方と複雑度 ----

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

checkstyle {
    toolVersion = libs.versions.checkstyle.get()
    maxWarnings = 0
}

spotless {
    java {
        googleJavaFormat(libs.versions.googleJavaFormat.get())
        formatAnnotations()
    }
}

// ---- テスト ----

jacoco {
    toolVersion = libs.versions.jacoco.get()
}

val postgresImage: String = providers.gradleProperty("postgresImage").get()

// -Punit=u1 のように渡すと、その目印（@Tag）が付いたテストだけを動かします
val unitTag = providers.gradleProperty("unit")

tasks.withType<Test>().configureEach {
    useJUnitPlatform {
        unitTag.orNull?.let { includeTags(it) }
    }
    systemProperty("bouquet.postgres.image", postgresImage)
    systemProperty("bouquet.artifacts.dir", layout.buildDirectory.dir("e2e-artifacts").get().asFile.path)
    testLogging {
        events("failed", "skipped")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

val e2eTestTask = tasks.register<Test>("e2eTest") {
    group = "verification"
    description = "画面からの通しのテストを動かします。"
    testClassesDirs = e2eTest.output.classesDirs
    classpath = e2eTest.runtimeClasspath
    shouldRunAfter(tasks.test)
    // 使わないブラウザーまで自動で取りに行かせません。Chromium は installTestBrowser で入れます
    environment("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1")
}

tasks.register<JavaExec>("installTestBrowser") {
    group = "bouquet"
    description = "テスト用の Chromium を入れます。"
    classpath = e2eTest.runtimeClasspath
    mainClass = "com.microsoft.playwright.CLI"
    args("install", "--only-shell", "chromium")
}
