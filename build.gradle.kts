import net.ltgt.gradle.errorprone.errorprone
import org.springframework.boot.gradle.plugin.SpringBootPlugin

buildscript {
    // 組み立ての部品の番号も、一覧（buildscript-gradle.lockfile）に残す。
    configurations.classpath {
        resolutionStrategy.activateDependencyLocking()
    }
}

plugins {
    java
    jacoco
    id("org.springframework.boot") version "4.2.1"
    id("com.diffplug.spotless") version "8.12.0"
    id("net.ltgt.errorprone") version "5.2.0"
}

group = "bouquet"

// 版の名前は ./bouquet が渡す。手元の組み立てでは「開発中」とする。
version = providers.gradleProperty("appVersion").getOrElse("dev")

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

jacoco {
    toolVersion = "0.8.16"
}

dependencyLocking {
    lockAllConfigurations()
}

// 入れ物の中で動かす、小さな確かめの処理。ほかの部品を使わない。
val healthCheck: SourceSet = sourceSets.create("healthCheck")

// ---- テストの種類 ----

// 写真を作る道具は、小さなテストの側にあり、すべてのテストが使う。
val testedOutput = sourceSets.main.get().output + sourceSets.test.get().output

val integrationTest: SourceSet = sourceSets.create("integrationTest") {
    compileClasspath += testedOutput
    runtimeClasspath += testedOutput
}

// 端から端のテストと測定は、つないだテストの道具（保存場所と仕組みの起動）を使う。
val e2eTest: SourceSet = sourceSets.create("e2eTest") {
    compileClasspath += testedOutput + integrationTest.output
    runtimeClasspath += testedOutput + integrationTest.output
}

val perfTest: SourceSet = sourceSets.create("perfTest") {
    compileClasspath += testedOutput + integrationTest.output
    runtimeClasspath += testedOutput + integrationTest.output
}

configurations {
    named(integrationTest.implementationConfigurationName) {
        extendsFrom(configurations.testImplementation.get())
    }
    named(integrationTest.runtimeOnlyConfigurationName) {
        extendsFrom(configurations.testRuntimeOnly.get())
    }
    listOf(e2eTest, perfTest).forEach { sourceSet ->
        named(sourceSet.implementationConfigurationName) {
            extendsFrom(configurations[integrationTest.implementationConfigurationName])
        }
        named(sourceSet.runtimeOnlyConfigurationName) {
            extendsFrom(configurations[integrationTest.runtimeOnlyConfigurationName])
        }
    }
}

dependencies {
    val bootBom = platform(SpringBootPlugin.BOM_COORDINATES)

    implementation(bootBom)
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-thymeleaf")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.flywaydb:flyway-core")
    implementation("org.bouncycastle:bcprov-jdk18on:1.87")
    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    // 失敗の記録に、保存場所が返した決まりの名前だけを残すため、型を使う。
    implementation("org.postgresql:postgresql")

    testImplementation(bootBom)
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.assertj:assertj-core")
    testImplementation("com.tngtech.archunit:archunit:1.5.1")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    "integrationTestImplementation"("org.testcontainers:testcontainers-postgresql")

    "e2eTestImplementation"("com.microsoft.playwright:playwright:1.66.1")
    "e2eTestImplementation"("com.deque.html.axe-core:playwright:4.14.1")
    "perfTestImplementation"("com.microsoft.playwright:playwright:1.66.1")

    errorprone("com.google.errorprone:error_prone_core:2.54.0")
}

// ---- 組み立てと検査 ----

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all,-processing,-classfile,-serial", "-Werror", "-parameters"))
    options.errorprone {
        allErrorsAsWarnings = false
    }
}

spotless {
    java {
        googleJavaFormat("2.0.0")
    }
}

// ---- テストを動かす ----

val unit = providers.gradleProperty("unit")

tasks.withType<Test>().configureEach {
    useJUnitPlatform {
        if (unit.isPresent) {
            includeTags(unit.get())
        }
    }
    // 印に合うテストが 1 件もなければ失敗にする。
    failOnNoDiscoveredTests = true
    var executed = 0L
    addTestListener(object : TestListener {
        override fun beforeSuite(suite: TestDescriptor) = Unit
        override fun beforeTest(testDescriptor: TestDescriptor) = Unit
        override fun afterTest(testDescriptor: TestDescriptor, result: TestResult) = Unit
        override fun afterSuite(suite: TestDescriptor, result: TestResult) {
            if (suite.parent == null) {
                executed = result.testCount
                logger.lifecycle("$path: ${result.testCount} 件（成功 ${result.successfulTestCount}、失敗 ${result.failedTestCount}、飛ばした ${result.skippedTestCount}）")
                if (executed == 0L) {
                    throw GradleException("$path: 動かすテストが 1 件もありません。")
                }
            }
        }
    })
    maxHeapSize = "1g"
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        showStackTraces = false
    }
}

fun registerTestTask(sourceSet: SourceSet, about: String, after: TaskProvider<*>) =
    tasks.register<Test>(sourceSet.name) {
        description = about
        group = "verification"
        testClassesDirs = sourceSet.output.classesDirs
        classpath = sourceSet.runtimeClasspath
        shouldRunAfter(after)
    }

val integrationTestTask = registerTestTask(integrationTest, "本物の PostgreSQL とつないだテスト", tasks.test)
val e2eTestTask = registerTestTask(e2eTest, "ブラウザを動かすテスト", integrationTestTask)
val perfTestTask = registerTestTask(perfTest, "速さの測定。verify には入れない", e2eTestTask)

// クラスごとに 2 つの処理へ分け、待ち時間を縮める。保存場所の入れ物は、処理ごとに別のものを起動する。
listOf(integrationTestTask, e2eTestTask).forEach { it { maxParallelForks = 2 } }

tasks.register<JavaExec>("installBrowsers") {
    description = "テスト用のブラウザと、それが使う OS の部品を入れる。GitHub の自動の確認だけで使う"
    group = "verification"
    classpath = e2eTest.runtimeClasspath
    mainClass = "com.microsoft.playwright.CLI"
    args("install", "--with-deps", "chromium", "webkit")
}

perfTestTask {
    // 行の割合を測る仕掛けは、同時に動く処理の間で同じ場所に書き込み、本番にない遅さを生む。
    configure<JacocoTaskExtension> {
        isEnabled = false
    }
    // 本物の入れ物と同じ 614m で測るときは、-PperfHeap=614m を付ける（Step 56）。
    maxHeapSize = providers.gradleProperty("perfHeap").getOrElse("2g")
    outputs.upToDateWhen { false }
}

// ---- 行の割合 ----

val testTasks = listOf(tasks.test, integrationTestTask, e2eTestTask)

tasks.jacocoTestReport {
    dependsOn(testTasks)
    executionData.setFrom(
        testTasks.map { task -> task.map { it.extensions.getByType<JacocoTaskExtension>().destinationFile!! } },
    )
    reports {
        xml.required = true
        html.required = true
    }
}

// 計算の対象のパッケージ。行の割合の規則と、対象があることの確かめが、この 1 つの一覧を使う。
val calculationPackages = listOf(
    "bouquet.stockplanning.calculation",
    "bouquet.purchasing.calculation",
    "bouquet.ordering.calculation",
    "bouquet.accounts.calculation",
    "bouquet.privacy.calculation",
)

// クラス単位の規則。名前の末尾の $* は、入れ子のクラスも含む。対象の一覧は、規則の includes から作る。
val calculationClasses = listOf(
    "bouquet.ordering.calculation.DeliveryChangeRules",
    "bouquet.stockplanning.calculation.LotAllocator",
    "bouquet.ordering.calculation.BundlingRules",
    "bouquet.ordering.calculation.BundlingInstructionRules",
    "bouquet.ordering.calculation.MonthlyCounts",
    "bouquet.ordering.calculation.RetentionCutoff",
    "bouquet.privacy.calculation.ErasureProgress",
    "bouquet.privacy.calculation.ErasureRules",
    "bouquet.privacy.calculation.LedgerLines",
    "bouquet.privacy.calculation.LedgerRetention",
    "bouquet.privacy.calculation.ServiceStateRules",
    "bouquet.privacy.calculation.DailySchedule",
    "bouquet.privacy.calculation.StatusRules",
    "bouquet.privacy.calculation.BackupNames",
    "bouquet.privacy.calculation.BackupRetention",
    "bouquet.privacy.calculation.RestoreGuards",
)

fun classRuleIncludes(name: String) = listOf(name, "$name\$*")

val calculationTargetsExist = tasks.register("calculationTargetsExist") {
    description = "行の割合の規則の対象のそれぞれに、クラスが 1 つ以上あることを確かめる（綴りの誤りで対象が空になるのを防ぐ）"
    group = "verification"
    dependsOn(tasks.classes)
    val classesDirs = sourceSets.main.get().output.classesDirs
    val packages = calculationPackages
    // 入れ子のクラスを持たない計算のクラスもあるため、存在を確かめるのはクラス本体の名前だけにする（入れ子の規則の includes は、そのまま残す）。
    val classRules = calculationClasses
    doLast {
        val empty = packages.filter { name ->
            val found = classesDirs.files.sumOf { dir ->
                dir.resolve(name.replace('.', '/')).listFiles { file -> file.name.endsWith(".class") }?.size ?: 0
            }
            found == 0
        }
        // 規則の includes のそれぞれに、当たるクラスが 1 つ以上あること。末尾の * は、名前の始まりが同じクラスに当たる。
        val emptyClasses = classRules.filter { rule ->
            val path = rule.replace('.', '/')
            val directory = path.substringBeforeLast('/')
            val name = path.substringAfterLast('/')
            val found = classesDirs.files.sumOf { dir ->
                dir.resolve(directory).listFiles { file ->
                    file.name.endsWith(".class") &&
                        if (name.endsWith("*")) file.name.startsWith(name.removeSuffix("*")) else file.name == "$name.class"
                }?.size ?: 0
            }
            found == 0
        }
        val missing = empty + emptyClasses
        if (missing.isNotEmpty()) {
            throw GradleException("行の割合の対象にクラスがありません: " + missing.joinToString("、"))
        }
    }
}

val calculationCoverage = tasks.register<JacocoCoverageVerification>("calculationCoverage") {
    description = "在庫予定、発注、受注、得意先の計算の行の 95% 以上を、対象ごとに、小さなテストで通す"
    group = "verification"
    dependsOn(tasks.test, calculationTargetsExist)
    executionData(tasks.test.get())
    sourceDirectories.from(sourceSets.main.get().java.sourceDirectories)
    classDirectories.from(
        sourceSets.main.get().output.classesDirs.asFileTree.matching {
            calculationPackages.forEach { include(it.replace('.', '/') + "/**") }
        },
    )
    violationRules {
        // 対象ごとに別の規則にして、片方が欠けても、もう片方の高さに隠れないようにする。
        calculationPackages.forEach { name ->
            rule {
                element = "PACKAGE"
                includes = listOf("$name*")
                limit {
                    counter = "LINE"
                    minimum = "0.95".toBigDecimal()
                }
            }
        }
        // 決めた計算のクラスは、クラスごとにも 95% 以上にする（パッケージ全体の高さに隠れないように）。
        calculationClasses.forEach { name ->
            rule {
                element = "CLASS"
                includes = classRuleIncludes(name)
                limit {
                    counter = "LINE"
                    minimum = "0.95".toBigDecimal()
                }
            }
        }
    }
}

val totalCoverage = tasks.register<JacocoCoverageVerification>("totalCoverage") {
    description = "全体の行の 80% 以上を、全部のテストで通す"
    group = "verification"
    dependsOn(tasks.jacocoTestReport)
    executionData.setFrom(tasks.jacocoTestReport.get().executionData)
    sourceDirectories.from(sourceSets.main.get().java.sourceDirectories)
    classDirectories.from(sourceSets.main.get().output.classesDirs)
    violationRules {
        rule {
            limit {
                counter = "LINE"
                minimum = "0.80".toBigDecimal()
            }
        }
    }
}

tasks.check {
    dependsOn(integrationTestTask, calculationCoverage)
}

tasks.register("verify") {
    description = "整形、検査、頼り方、全部のテスト、行の割合を、まとめて確かめる"
    group = "verification"
    dependsOn(tasks.check, e2eTestTask, totalCoverage)
}

// ---- 起動できる形 ----

springBoot {
    mainClass = "bouquet.BouquetApplication"
    buildInfo {
        excludes = setOf("time")
    }
}

tasks.bootJar {
    archiveFileName = "bouquet.jar"
}

tasks.jar {
    enabled = false
}

// デモ環境（Heroku Postgres）の使い手は 1 つだけで、使い手を作れない。表の変更のうち、使い手の作成と権限（bouquet_app、bouquet_backup）だけを除いた写しを作る。
// 通常の変更（src/main/resources/db/migration）は変えない。デモの入れ物だけが、この写しを使う。
val demoMigrations = tasks.register("demoMigrations") {
    description = "デモ環境の入れ物に入れる、使い手の作成と権限を除いた表の変更を作る"
    group = "build"
    val source = layout.projectDirectory.dir("src/main/resources/db/migration")
    val target = layout.buildDirectory.dir("demo-migration")
    inputs.dir(source)
    outputs.dir(target)
    doLast {
        val out = target.get().asFile
        out.deleteRecursively()
        out.mkdirs()
        val grants = Regex("(?m)^GRANT [^;]*TO bouquet_app;[ \\t]*\\r?\\n")
        val passwordReset = Regex("(?s)-- 控えを読む使い手のパスワードを.*?\\n\\$\\$;?[ \\t]*(\\r?\\n)?")
        val backupReader = Regex("(?s)-- 控えを読むだけの使い手.*?\\n\\$\\$;[ \\t]*\\r?\\n")
        source.asFile.listFiles { file -> file.name.endsWith(".sql") }!!.sortedBy { it.name }.forEach { file ->
            val text = file.readText().replace(grants, "").replace(backupReader, "").replace(passwordReset, "")
            // 除ききれていなければ、気づかずに配備しない。
            if (Regex("CREATE ROLE|pg_read_all_data|(?m)^\\s*GRANT .* TO bouquet_").containsMatchIn(text)) {
                throw GradleException("${file.name}: 使い手の作成か権限が残っています。")
            }
            out.resolve(file.name).writeText(text)
        }
    }
}

// 結合テストが、この写しで表を作れることを確かめる。
integrationTestTask {
    dependsOn(demoMigrations)
}

tasks.register("demoFiles") {
    description = "デモ環境の入れ物に入れるファイルを作る（jar と、使い手を除いた表の変更）"
    group = "build"
    dependsOn(tasks.bootJar, demoMigrations)
}

tasks.register("containerFiles") {
    description = "入れ物に入れるファイルを作る。./bouquet が使う"
    group = "build"
    dependsOn(tasks.bootJar, tasks.named(healthCheck.classesTaskName))
}
