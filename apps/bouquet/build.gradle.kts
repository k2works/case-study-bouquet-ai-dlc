import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import org.springframework.boot.gradle.plugin.SpringBootPlugin
import org.springframework.boot.gradle.tasks.run.BootRun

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

// 速さを測るテストの目印です。ふだんのテストと CI では動かしません
val speedTag = "speed"

tasks.withType<Test>().configureEach {
    useJUnitPlatform {
        if (name == "measureSpeed") {
            includeTags(speedTag)
        } else {
            unitTag.orNull?.let { includeTags(it) }
            excludeTags(speedTag)
        }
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

val installTestBrowser = tasks.register<JavaExec>("installTestBrowser") {
    group = "bouquet"
    description = "テスト用の Chromium を入れます。"
    classpath = e2eTest.runtimeClasspath
    mainClass = "com.microsoft.playwright.CLI"
    args("install", "--only-shell", "chromium")
}

e2eTestTask { mustRunAfter(installTestBrowser) }

tasks.register<Test>("measureSpeed") {
    group = "bouquet"
    description = "画面と保存の速さを測ります。「すべて確かめる」には入りません。"
    testClassesDirs = e2eTest.output.classesDirs
    classpath = e2eTest.runtimeClasspath
    maxHeapSize = "1g"
    environment("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1")
    outputs.upToDateWhen { false }
    testLogging.showStandardStreams = true
}

// ---- カバレッジ：部品のテストと、画面からの通しのテストを合わせて数えます ----

tasks.jacocoTestReport {
    dependsOn(tasks.test, e2eTestTask)
    executionData(tasks.test.get(), e2eTestTask.get())
    reports.csv.required = true
}

tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.jacocoTestReport)
    executionData(tasks.test.get(), e2eTestTask.get())
    violationRules {
        rule {
            limit {
                counter = "LINE"
                minimum = "0.80".toBigDecimal()
            }
        }
    }
}

// ---- JavaScript と CSS の検査 ----

val installNpmPackages = tasks.register<Exec>("installNpmPackages") {
    group = "bouquet"
    description = "JavaScript と CSS の検査の道具を、固定した版で入れます。"
    inputs.files("package.json", "package-lock.json")
    outputs.file("node_modules/.package-lock.json")
    commandLine("npm", "ci", "--no-fund")
}

val lintJavaScript = tasks.register<Exec>("lintJavaScript") {
    group = "verification"
    description = "JavaScript の書き方と複雑度を検査します。"
    dependsOn(installNpmPackages)
    commandLine("npm", "run", "lint")
}

val checkWebFormat = tasks.register<Exec>("checkWebFormat") {
    group = "verification"
    description = "JavaScript と CSS の形を検査します。"
    dependsOn(installNpmPackages)
    commandLine("npm", "run", "format:check")
}

// ---- すべて確かめる：開発者のパソコンと CI で同じものを動かします ----

val staticChecks = listOf(tasks.named("spotlessCheck"), lintJavaScript, checkWebFormat) +
    sourceSets.map { tasks.named(it.getTaskName("checkstyle", null)) }

tasks.test {
    mustRunAfter(staticChecks)
    // LocalSettingsTest が、準備の操作をこのファイルから動かして確かめます
    inputs.files("build.gradle.kts", ".env.example").withPathSensitivity(PathSensitivity.RELATIVE)
    // MigrationFailureTest が、案内の見出しが手順書にあることを確かめます
    inputs.files(fileTree("../../docs/operation/bouquet")).withPathSensitivity(PathSensitivity.RELATIVE)
}
e2eTestTask { mustRunAfter(staticChecks) }

tasks.register("verifyAll") {
    group = "bouquet"
    description = "ビルド、検査、すべてのテスト、カバレッジを確かめます。CI と同じです。"
    dependsOn(tasks.assemble, staticChecks, installTestBrowser, tasks.jacocoTestCoverageVerification)
}

// ---- 手元の設定（.env.local）。値は画面に出しません ----

val settingsExample = file(".env.example")
val settingsFile = file(".env.local")

fun newPassword(): String {
    val bytes = ByteArray(24).also { SecureRandom().nextBytes(it) }
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}

/** ログインの失敗の記録に使う鍵です。アプリは、標準の Base64 で 32 バイト以上を求めます。 */
fun newKey(): String =
    Base64.getEncoder().encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) })

/** 見本の行を、手元の設定の行にします。秘密の値だけは、ここで作ります。 */
fun filled(line: String): String = when {
    line.matches(Regex("[A-Z_]+_PASSWORD=")) -> line + newPassword()
    line == "BOUQUET_LOGIN_FAILURE_KEY=" -> line + newKey()
    else -> line
}

fun isItem(line: String) = line.contains("=") && !line.startsWith("#")

fun nameOf(line: String) = line.substringBefore("=").trim()

fun localSettings(): Map<String, String> {
    if (!settingsFile.exists()) {
        throw GradleException(".env.local がありません。先に setupDev で準備してください。")
    }
    return settingsFile.readLines()
        .filter(::isItem)
        .associate { nameOf(it) to it.substringAfter("=").trim() }
}

/** 初めから本人だけが読める権限で作ります。もうあれば失敗します。 */
fun createPrivateFile(path: Path): Path = Files.createFile(
    path,
    PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")),
)

/** 今ある中身はそのままにして、末尾に行を足します。途中で止まっても元の設定をなくさないように、別のファイルに全部書いてから入れ替えます。 */
fun appendToSettings(lines: List<String>) {
    val old = settingsFile.readBytes()
    val separator = if (old.isEmpty() || old.last() == '\n'.code.toByte()) "" else "\n"
    val added = separator + lines.joinToString("\n", postfix = "\n")
    val next = settingsFile.toPath().resolveSibling(".env.local.${UUID.randomUUID()}")
    try {
        Files.write(createPrivateFile(next), old + added.toByteArray())
        Files.move(next, settingsFile.toPath(), StandardCopyOption.ATOMIC_MOVE)
    } finally {
        Files.deleteIfExists(next)
    }
}

val createLocalSettings = tasks.register("createLocalSettings") {
    group = "bouquet"
    description = "手元の設定 .env.local を作ります。もうあるときは、足りない項目だけを足します。"
    doLast {
        val example = settingsExample.readLines()
        if (!settingsFile.exists()) {
            createPrivateFile(settingsFile.toPath())
            settingsFile.writeText(example.joinToString("\n", postfix = "\n", transform = ::filled))
            logger.lifecycle(".env.local を作りました。スタッフのパスワードは、エディターで開いて見てください。")
            return@doLast
        }
        val present = localSettings().keys
        val missing = example.filter { isItem(it) && nameOf(it) !in present }
        if (missing.isEmpty()) {
            logger.lifecycle(".env.local に足りない項目はありません。何も変えませんでした。")
            return@doLast
        }
        appendToSettings(missing.map(::filled))
        // 値は出さず、項目の名前だけを知らせます
        logger.lifecycle(".env.local に、足りない項目を足しました：${missing.joinToString("、", transform = ::nameOf)}")
    }
}

tasks.register("setupDev") {
    group = "bouquet"
    description = "準備をします。手元の設定、検査の道具、テスト用のブラウザーを用意します。"
    dependsOn(createLocalSettings, installNpmPackages, installTestBrowser)
}

// ---- 開発用のデータベース ----

fun Exec.compose(vararg arguments: String) {
    group = "bouquet"
    commandLine("docker", "compose", "--env-file", settingsFile.path, *arguments)
    environment("BOUQUET_POSTGRES_IMAGE", postgresImage)
    doFirst { localSettings() }
}

tasks.register<Exec>("dbUp") {
    description = "開発用のデータベースを動かし、使えるようになるまで待ちます。"
    compose("up", "--detach", "--wait")
}

tasks.register<Exec>("dbDown") {
    description = "開発用のデータベースを止めます。中身は残ります。"
    compose("down")
}

val deleteData = providers.gradleProperty("deleteData")

tasks.register<Exec>("dbReset") {
    description = "開発用のデータベースの中身をすべて消します。戻せません。-PdeleteData=yes が要ります。"
    compose("down", "--volumes")
    // 引数がないときは、Docker を呼ぶ前に止めます
    doFirst {
        if (deleteData.orNull != "yes") {
            throw GradleException("中身をすべて消す操作です。戻せません。消してよいときだけ、-PdeleteData=yes を付けてください。")
        }
    }
}

// ---- 表の変更が止まったときに、合わない商品を探して直す操作。使い方は手順書の「表の変更が止まったとき」にあります ----

/** 操作の名前と、-P で渡された値を、プログラムの引数で渡します。足りない値は、プログラムが断ります。 */
fun JavaExec.repairCatalog(vararg properties: String) {
    group = "bouquet"
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass = "com.bouquet.catalog.internal.CatalogRepairCommand"
    args(name)
    args(properties.map { providers.gradleProperty(it).getOrElse("") })
    // 渡すのはデータベースのパスワードだけです
    doFirst {
        val password = "BOUQUET_DB_PASSWORD"
        environment(password, localSettings()[password].orEmpty())
    }
}

tasks.register<JavaExec>("findCatalogProblems") {
    description = "表の変更の決まりに合わない商品を、すべて出します。データは変えません。"
    repairCatalog()
}

tasks.register<JavaExec>("renameProduct") {
    description = "合わない商品 1 つの名前を変えます。-Pproduct=item か bouquet、-Pid、-PnewName が要ります。"
    repairCatalog("product", "id", "newName")
}

tasks.register<JavaExec>("removeDuplicateLine") {
    description = "花束の中で重なっている単品の行を 1 つ外します。-Pbouquet、-Pline、-Pitem が要ります。"
    repairCatalog("bouquet", "line", "item")
}

// ---- 受注の表の変更（V6）が止まったときに、重なった確定用の番号を探して付け替える操作。使い方は手順書の「表の変更が止まったとき」にあります ----

/** 操作の名前と、-P で渡された値を、プログラムの引数で渡します。足りない値は、プログラムが断ります。 */
fun JavaExec.repairOrdering(vararg properties: String) {
    group = "bouquet"
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass = "com.bouquet.ordering.internal.OrderingRepairCommand"
    args(name)
    args(properties.map { providers.gradleProperty(it).getOrElse("") })
    // 渡すのはデータベースのパスワードだけです
    doFirst {
        val password = "BOUQUET_DB_PASSWORD"
        environment(password, localSettings()[password].orEmpty())
    }
}

tasks.register<JavaExec>("findDuplicateSubmissions") {
    description = "確定用の番号が重なっている受注を、組ごとにすべて出します。番号の値は出さず、データは変えません。"
    repairOrdering()
}

tasks.register<JavaExec>("reissueSubmissionKey") {
    description = "重なっている組の受注 1 件の確定用の番号を付け替えます。-Porder と、探す操作に出た -Pgroup が要ります。"
    repairOrdering("order", "group")
}

// ---- 手順書の道具：アカウントと受注の運用。使い方は docs/operation/bouquet/アカウントと受注の運用手順書.md ----

/**
 * 操作の名前と、-P で渡された値を、プログラムの引数で渡します。足りない値は、プログラムが断ります。
 *
 * パスワードなどの秘密は、引数にも環境変数にも入れず、標準入力から渡します。環境変数で渡すのは、接続の設定と、ログインの失敗の記録の鍵だけです。
 */
fun operation(name: String, summary: String, vararg properties: String) =
    tasks.register<JavaExec>(name) {
        group = "bouquet"
        description = summary
        classpath = sourceSets.main.get().runtimeClasspath
        mainClass = "com.bouquet.tool.ToolMain"
        standardInput = System.`in`
        args(name)
        args(properties.map { providers.gradleProperty(it).getOrElse("") })
        doFirst {
            val settings = localSettings()
            environment("SPRING_PROFILES_ACTIVE", "dev")
            environment("BOUQUET_DB_PASSWORD", settings["BOUQUET_DB_PASSWORD"].orEmpty())
            environment("BOUQUET_LOGIN_FAILURE_KEY", settings["BOUQUET_LOGIN_FAILURE_KEY"].orEmpty())
        }
    }

operation(
    "addStaff",
    "スタッフを追加します。-Pname、-Pemail、-Proles（FLORIST、PURCHASER、ORDER_CLERK をコンマで区切る）が要ります。パスワードは標準入力の 2 行です。",
    "name", "email", "roles",
)
operation(
    "deactivateStaff",
    "スタッフを停止します。元に戻せません。-Pemail が要ります。",
    "email",
)
operation(
    "resetPassword",
    "パスワードを再設定します。-Pkind（customer か staff）と -Pemail が要ります。新しいパスワードは標準入力の 2 行です。",
    "kind", "email",
)
operation(
    "verifyCustomer",
    "得意先の本人を、氏名と電話番号で照合します。-Pemail が要ります。氏名と電話番号は標準入力の 2 行です。",
    "email",
)
operation(
    "eraseCustomer",
    "会員と、その会員の全受注の個人情報を消します。戻せません。-Pemail が要ります。",
    "email",
)
operation(
    "eraseOrder",
    "受注 1 件の個人情報を消します。戻せません。-Porder（注文番号）と -Ptarget（recipient、orderer、both）が要ります。",
    "order", "target",
)
operation(
    "checkErased",
    "個人情報が消えたかを確かめます。値は出さず、データは変えません。-PcustomerId、-Porders（コンマで区切る）、-Ptarget のどれかが要ります。",
    "customerId", "orders", "target",
)

// ---- アプリ ----

fun JavaExec.useLocalSettings() {
    environment("SPRING_PROFILES_ACTIVE", "dev")
    doFirst { environment(localSettings()) }
}

tasks.named<BootRun>("bootRun") {
    group = "bouquet"
    description = "表の変更を当ててから、アプリを http://127.0.0.1:8080 で動かします。"
    maxHeapSize = "1g"
    useLocalSettings()
}

tasks.register<BootRun>("bootRunDemo") {
    group = "bouquet"
    description = "デモを http://127.0.0.1:8080 で動かします。開発用のデータベースを、架空のデータで作り直します。"
    mainClass = "com.bouquet.BouquetApplication"
    classpath = sourceSets.main.get().runtimeClasspath
    maxHeapSize = "1g"
    useLocalSettings()
    // dev に demo を重ねます。手元では、PC の中だけで受け付け、http でも Cookie が使えるようにします
    environment("SPRING_PROFILES_ACTIVE", "dev,demo")
    environment("SERVER_ADDRESS", "127.0.0.1")
    environment("BOUQUET_COOKIES_SECURE", "false")
}

tasks.register<JavaExec>("seedStaff") {
    group = "bouquet"
    description = "開発用のスタッフ 4 人を作ります。2 回動かしても増えません。"
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass = "com.bouquet.BouquetApplication"
    args("--bouquet.seed-staff=true", "--spring.main.web-application-type=none")
    useLocalSettings()
}
