package bouquet.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.shared.Actor;
import bouquet.shared.Result;
import bouquet.shared.database.Transactions;
import bouquet.testing.Fixtures;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;

@Tag("u5")
@DisplayName("K4 lockProduct（BR31.2、BR35.2、NFR7.18。U5 が足した）")
class CatalogLockProductTest {
  private static final Actor SATO = Actor.staff("sato", true);

  private static TestDatabase database;
  private static TestApp app;
  private static Catalog catalog;
  private static Transactions transactions;

  @BeforeAll
  static void start() {
    database = TestDatabase.migrated();
    app = TestApp.withoutWeb(database.app(), new TestClock("2026-04-06T00:20:00Z"));
    catalog = app.get(Catalog.class);
    transactions = app.get(Transactions.class);
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  @BeforeEach
  void prepare() {
    Fixtures.clearBusinessData(database.asOwner());
    Fixtures.item(database.asOwner(), "A001", 7);
    Fixtures.product(database.asOwner(), "BQ1", "A001");
  }

  @Test
  @DisplayName("取引の外では使えない")
  void needsTransaction() {
    assertThatThrownBy(() -> catalog.lockProduct("BQ1", LockMode.SHARED))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("ない商品は空を返す")
  void returnsEmptyForUnknownProduct() {
    var found =
        transactions.runInOneTransaction(
            SATO, () -> Result.done(catalog.lockProduct("NONE", LockMode.UPDATE).isPresent()));

    assertThat(found.value()).isFalse();
  }

  @Test
  @DisplayName("getProducts と同じ項目に、使われた印を足して返す")
  void returnsProductWithUsedMark() {
    var before =
        transactions.runInOneTransaction(
            SATO, () -> Result.done(catalog.lockProduct("BQ1", LockMode.UPDATE).orElseThrow()));
    catalog.markUsed(CatalogKind.PRODUCT, "BQ1");
    var after =
        transactions.runInOneTransaction(
            SATO, () -> Result.done(catalog.lockProduct("BQ1", LockMode.SHARED).orElseThrow()));

    var listed = catalog.getProducts(java.util.List.of("BQ1")).getFirst();
    assertThat(before.value().isUsed()).isFalse();
    assertThat(after.value().isUsed()).isTrue();
    assertThat(after.value().name()).isEqualTo(listed.name());
    assertThat(after.value().recipe()).isEqualTo(listed.recipe());
    assertThat(after.value().priceIncludingTax()).isEqualTo(listed.priceIncludingTax());
  }

  @Test
  @DisplayName("共有の押さえは、ほかの共有を妨げず、更新の押さえは待たせる")
  void sharedAllowsSharedButUpdateBlocks() {
    transactions.runInOneTransaction(
        SATO,
        () -> {
          catalog.lockProduct("BQ1", LockMode.SHARED);
          // 別の接続から、待たずに共有で押さえられる。更新は押さえられない。
          assertThatNoWait("FOR SHARE NOWAIT").isTrue();
          assertThatNoWait("FOR UPDATE NOWAIT").isFalse();
          return Result.done(true);
        });
    transactions.runInOneTransaction(
        SATO,
        () -> {
          catalog.lockProduct("BQ1", LockMode.UPDATE);
          assertThatNoWait("FOR SHARE NOWAIT").isFalse();
          return Result.done(true);
        });
  }

  private static org.assertj.core.api.AbstractBooleanAssert<?> assertThatNoWait(String clause) {
    // 別の接続で行うため、別の取引になる。
    try {
      var connection = database.ownerDataSource().getConnection();
      try (connection) {
        connection.setAutoCommit(false);
        try (var statement = connection.createStatement()) {
          statement.execute("SELECT 1 FROM product WHERE product_code = 'BQ1' " + clause);
          return assertThat(true);
        } catch (java.sql.SQLException e) {
          // 55P03 は、押さえられず待たずに諦めた。この値は「押さえを取れたか」なので、諦めたら false。
          assertThat(e.getSQLState()).isEqualTo("55P03");
          return assertThat(false);
        } finally {
          connection.rollback();
        }
      }
    } catch (java.sql.SQLException e) {
      throw new CannotAcquireLockException("接続できません。", e);
    }
  }

  @Test
  @DisplayName("U2 の商品の変更は、同じ入口の更新の押さえで、今までと同じ結果になる")
  void changeProductStillWorks() {
    var current = catalog.findProduct("BQ1").orElseThrow();
    var input =
        new ProductInput(
            "新しい名前",
            current.description(),
            current.priceIncludingTax(),
            current.recipe().stream()
                .map(line -> new ProductInput.Line(line.itemCode(), line.quantity()))
                .toList());

    var changed = catalog.changeProduct(SATO, "BQ1", current.version(), input);
    assertThat(changed.isDone()).isTrue();
    assertThat(catalog.findProduct("BQ1").orElseThrow().name()).isEqualTo("新しい名前");
  }
}
