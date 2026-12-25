package com.example.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.AccessTarget;
import com.tngtech.archunit.core.domain.AccessTarget.CodeUnitCallTarget;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 部品の境目（LC2 の 6 つの決まり）を確かめる。 */
@Tag("u1")
@Tag("u3")
@DisplayName("部品の境目")
class ComponentBoundaryTest {

  private static final String ROOT = "com.example.bouquet.";

  /** 部品ごとの、呼んでよい相手（LC1 の矢印）。shared は、どこからでも使える。 */
  private static final Map<String, Set<String>> ALLOWED =
      Map.ofEntries(
          Map.entry("staffaccess", Set.of()),
          Map.entry("productcatalog", Set.of()),
          Map.entry("inventory", Set.of("productcatalog")),
          Map.entry("ordering", Set.of("productcatalog")),
          Map.entry("inventoryprojection", Set.of("productcatalog", "inventory", "ordering")),
          // 削除だけが、3 つの部品に尋ねてから消す（LC12）
          Map.entry("catalogremoval", Set.of("productcatalog", "inventory", "ordering")),
          Map.entry(
              "staffui",
              Set.of(
                  "staffaccess",
                  "productcatalog",
                  "inventory",
                  "ordering",
                  "inventoryprojection",
                  "catalogremoval")),
          Map.entry("storefrontui", Set.of("productcatalog", "ordering")),
          Map.entry("gateway", Set.of("staffui", "staffaccess", "storefrontui")),
          Map.entry(
              "bootstrap",
              Set.of(
                  "staffaccess",
                  "productcatalog",
                  "inventory",
                  "ordering",
                  "staffui",
                  "storefrontui",
                  "gateway")),
          Map.entry("shared", Set.of()));

  /** 業務の部品。ほかの部品には application だけを見せる。 */
  private static final Set<String> BUSINESS =
      Set.of(
          "staffaccess",
          "productcatalog",
          "inventory",
          "ordering",
          "inventoryprojection",
          "catalogremoval");

  private static final Set<String> CLOCK_READERS =
      Set.of("staffui", "storefrontui", "gateway", "bootstrap");

  private static final Set<String> CLOCK_CALLS =
      Set.of(
          "java.lang.System.currentTimeMillis",
          "java.lang.System.nanoTime",
          "java.util.Date.<init>");

  /** 得意先の画面の部品は、受注の取り消しを、呼び出しでもメソッド参照でも使わない（BR46.1、SD53）。 */
  private static final ArchCondition<JavaClass> STOREFRONT_DOES_NOT_CANCEL =
      new ArchCondition<>("得意先の画面は受注を取り消さない") {
        @Override
        public void check(JavaClass origin, ConditionEvents events) {
          if (!componentOf(origin).equals("storefrontui")) {
            return;
          }
          // 呼び出しとメソッド参照の両方を含む
          origin.getCodeUnitAccessesFromSelf().stream()
              .filter(access -> cancelsOrder(access.getTarget()))
              .forEach(access ->
                  events.add(SimpleConditionEvent.violated(access, access.getDescription())));
        }
      };

  private static JavaClasses classes;

  @BeforeAll
  static void importClasses() {
    classes =
        new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.example.bouquet");
  }

  @Test
  @DisplayName("1. 部品どうしの呼び出しは、決めた向きだけ")
  void componentsDependOnlyInAllowedDirections() {
    check("決めた向きだけに頼る", ComponentBoundaryTest::isAllowedDirection);
  }

  @Test
  @DisplayName("2. ほかの部品から使えるのは application だけ")
  void othersSeeOnlyApplication() {
    check(
        "ほかの部品の application だけを使う",
        dependency -> {
          String target = componentOf(dependency.getTargetClass());
          return !BUSINESS.contains(target)
              || target.equals(componentOf(dependency.getOriginClass()))
              || isInLayer(dependency.getTargetClass(), "application");
        });
  }

  @Test
  @DisplayName("3. domain は、Spring、SQL、画面、時計を使わない")
  void domainIsPure() {
    check(
        "domain は道具に頼らない",
        dependency ->
            !isInLayer(dependency.getOriginClass(), "domain")
                || !isTool(dependency.getTargetClass()));
  }

  @Test
  @DisplayName("4. SQL は infrastructure だけにある（bootstrap の表を作る部分を除く）")
  void sqlStaysInInfrastructure() {
    check(
        "SQL の道具は infrastructure だけが使う",
        dependency ->
            !isSql(dependency.getTargetClass())
                || isInLayer(dependency.getOriginClass(), "infrastructure")
                || componentOf(dependency.getOriginClass()).equals("bootstrap"));
  }

  @Test
  @DisplayName("5. 時計を読むのは、画面の部品、gateway、bootstrap だけ")
  void onlyEntryPointsReadTheClock() {
    ArchRuleDefinition.classes()
        .should(
            new ArchCondition<JavaClass>("時計を読まない") {
              @Override
              public void check(JavaClass origin, ConditionEvents events) {
                if (CLOCK_READERS.contains(componentOf(origin))
                    || origin.getSimpleName().equals("JapanClock")) {
                  return;
                }
                origin.getCodeUnits().stream()
                    .map(JavaCodeUnit::getCallsFromSelf)
                    .flatMap(Set::stream)
                    .filter(call -> readsClock(call.getTarget()))
                    .forEach(call ->
                        events.add(SimpleConditionEvent.violated(call, call.getDescription())));
              }
            })
        .check(classes);
  }

  @Test
  @DisplayName("6. 記録の道具を直接使うのは、shared の記録の部品だけ")
  void onlyOperationLogUsesLoggers() {
    check(
        "記録の道具は shared.operationlog だけが使う",
        dependency ->
            !isLogger(dependency.getTargetClass())
                || dependency
                    .getOriginClass()
                    .getPackageName()
                    .equals(ROOT + "shared.operationlog"));
  }

  @Test
  @DisplayName("7. 小数の型を、値にも、受け渡しにも使わない（NFR14.3）")
  void noFractionalNumbers() {
    ArchRuleDefinition.classes()
        .should(
            new ArchCondition<JavaClass>("小数の型を使わない") {
              @Override
              public void check(JavaClass origin, ConditionEvents events) {
                origin.getFields().stream()
                    .filter(field -> isFractional(field.getRawType()))
                    .forEach(field ->
                        events.add(SimpleConditionEvent.violated(field, field.getFullName())));
                origin.getCodeUnits().stream()
                    .filter(unit ->
                        isFractional(unit.getRawReturnType())
                            || unit.getRawParameterTypes().stream()
                                .anyMatch(ComponentBoundaryTest::isFractional))
                    .forEach(unit ->
                        events.add(SimpleConditionEvent.violated(unit, unit.getFullName())));
              }
            })
        .check(classes);
  }

  @Test
  @Tag("u6")
  @DisplayName("8. 在庫推移が受注から受け取るのは、花材の番号、出荷日、本数だけ（SD15、NFR8.4）")
  void projectionSeesNoPersonalData() {
    check(
        "在庫推移は Ordering の窓口と Demand だけを使う",
        dependency ->
            !componentOf(dependency.getOriginClass()).equals("inventoryprojection")
                || !componentOf(dependency.getTargetClass()).equals("ordering")
                || Set.of("Ordering", "Demand")
                    .contains(dependency.getTargetClass().getSimpleName()));
    assertThat(classes.get(ROOT + "ordering.application.Demand").getFields())
        .extracting(JavaField::getName)
        .containsExactlyInAnyOrder("materialId", "shippingDate", "quantity");
  }

  @Test
  @Tag("u6")
  @DisplayName("9. 在庫推移の読み取り役は、同じまとまりの中からだけ見える（LC9）")
  void projectionReaderIsHidden() {
    JavaClass reader = classes.get(ROOT + "inventoryprojection.application.ProjectionReader");

    assertThat(reader.getModifiers()).doesNotContain(JavaModifier.PUBLIC);
    assertThat(reader.getDirectDependenciesToSelf())
        .isNotEmpty()
        .allMatch(dependency ->
            dependency.getOriginClass().getPackageName().equals(reader.getPackageName()));
  }

  @Test
  @Tag("u9")
  @DisplayName("10. 得意先の画面の部品は、受注の取り消しを使わない（BR46.1、SD53）")
  void storefrontDoesNotCancel() {
    ArchRuleDefinition.classes().should(STOREFRONT_DOES_NOT_CANCEL).check(classes);
  }

  @Test
  @Tag("u9")
  @DisplayName("11. 取り消しを直接呼ぶ違反の部品を、決まりが 1 つの違反として見分ける")
  void findsCancelCall() throws ClassNotFoundException {
    assertThat(violationsIn("CancelCallProbe")).hasSize(1);
  }

  @Test
  @Tag("u9")
  @DisplayName("12. 取り消しをメソッド参照で持つ違反の部品を、決まりが 1 つの違反として見分ける")
  void findsCancelReference() throws ClassNotFoundException {
    assertThat(violationsIn("CancelReferenceProbe")).hasSize(1);
  }

  /** 試験の中にある違反の部品 1 つだけを読み込んで、取り消しの決まりに当てたときの違反。 */
  private static List<String> violationsIn(String probe) throws ClassNotFoundException {
    JavaClasses probes =
        new ClassFileImporter().importClasses(Class.forName(ROOT + "storefrontui." + probe));
    return ArchRuleDefinition.classes()
        .should(STOREFRONT_DOES_NOT_CANCEL)
        .evaluate(probes)
        .getFailureReport()
        .getDetails();
  }

  private static boolean cancelsOrder(AccessTarget target) {
    return target.getOwner().getName().equals(ROOT + "ordering.application.Ordering")
        && target.getName().equals("cancelOrder");
  }

  private static void check(String description, Predicate<Dependency> allowed) {
    ArchRuleDefinition.classes()
        .should(
            new ArchCondition<JavaClass>(description) {
              @Override
              public void check(JavaClass origin, ConditionEvents events) {
                origin.getDirectDependenciesFromSelf().stream()
                    .filter(allowed.negate())
                    .forEach(dependency ->
                        events.add(
                            SimpleConditionEvent.violated(
                                dependency, dependency.getDescription())));
              }
            })
        .check(classes);
  }

  private static boolean isAllowedDirection(Dependency dependency) {
    if (!dependency.getTargetClass().getPackageName().startsWith(ROOT)) {
      return true;
    }
    String origin = componentOf(dependency.getOriginClass());
    String target = componentOf(dependency.getTargetClass());
    Set<String> allowed =
        Optional.ofNullable(ALLOWED.get(origin))
            .orElseThrow(() -> new AssertionError("一覧にないまとまりです: " + origin));
    return origin.equals(target) || target.equals("shared") || allowed.contains(target);
  }

  private static String componentOf(JavaClass type) {
    String name = type.getPackageName() + ".";
    if (!name.startsWith(ROOT)) {
      return "";
    }
    String rest = name.substring(ROOT.length());
    return rest.substring(0, Math.max(0, rest.indexOf('.')));
  }

  private static boolean isInLayer(JavaClass type, String layer) {
    return type.getPackageName()
        .matches("com\\.example\\.bouquet\\.[a-z]+\\." + layer + "(\\..+)?");
  }

  private static boolean isTool(JavaClass type) {
    String name = type.getPackageName();
    return name.startsWith("org.springframework")
        || name.startsWith("jakarta.")
        || name.startsWith("org.thymeleaf")
        || isSql(type)
        || type.isAssignableTo(Clock.class)
        || type.getSimpleName().equals("JapanClock");
  }

  private static boolean isSql(JavaClass type) {
    String name = type.getPackageName();
    return name.startsWith("org.springframework.jdbc")
        || name.startsWith("javax.sql")
        || (name.equals("java.sql") && !type.getSimpleName().equals("SQLException"));
  }

  private static boolean isFractional(JavaClass type) {
    return Set.of("double", "float", "java.lang.Double", "java.lang.Float", "java.math.BigDecimal")
        .contains(type.getName());
  }

  private static boolean isLogger(JavaClass type) {
    String name = type.getPackageName();
    return name.startsWith("org.slf4j")
        || name.startsWith("ch.qos.logback")
        || name.startsWith("java.util.logging")
        || name.startsWith("org.apache.commons.logging")
        || type.getName().startsWith("java.lang.System$Logger");
  }

  private static boolean readsClock(CodeUnitCallTarget target) {
    JavaClass owner = target.getOwner();
    String name = target.getName();
    return CLOCK_CALLS.contains(owner.getName() + "." + name)
        || (owner.getPackageName().equals("java.time") && name.equals("now"))
        || owner.isAssignableTo(Clock.class)
        || owner.getSimpleName().equals("JapanClock");
  }
}
