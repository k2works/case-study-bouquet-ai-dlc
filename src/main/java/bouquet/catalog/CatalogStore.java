package bouquet.catalog;

import bouquet.shared.database.SqlTime;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 基本情報の読み書き。 */
@Repository
class CatalogStore {
  private final JdbcClient jdbc;

  CatalogStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  // ---- 仕入先 ----

  /** 同じ番号がなければ足す。同時に足しても、1 つだけができる。 */
  boolean insertSupplier(SupplierRecord supplier) {
    return jdbc.sql(
                """
                /* catalog.insertSupplier */
                INSERT INTO supplier
                  (supplier_id, name, contact, is_active, is_used, version, updated_by, updated_at)
                VALUES
                  (:supplierId, :name, :contact, :isActive, :isUsed, :version, :updatedBy, :updatedAt)
                ON CONFLICT (supplier_id) DO NOTHING
                """)
            .params(parametersOf(supplier))
            .update()
        == 1;
  }

  /** 読んだときの版と今の版が同じときだけ変え、版を 1 増やす。 */
  boolean updateSupplier(SupplierRecord supplier, int readVersion) {
    return jdbc.sql(
                """
                /* catalog.updateSupplier */
                UPDATE supplier
                SET name = :name, contact = :contact, version = version + 1,
                    updated_by = :updatedBy, updated_at = :updatedAt
                WHERE supplier_id = :supplierId AND version = :readVersion
                """)
            .params(parametersOf(supplier))
            .param("readVersion", readVersion)
            .update()
        == 1;
  }

  Optional<SupplierRecord> findSupplier(String supplierId) {
    return jdbc.sql(
            "/* catalog.findSupplier */ SELECT * FROM supplier WHERE supplier_id = :supplierId")
        .param("supplierId", supplierId)
        .query((row, number) -> supplierOf(row))
        .optional();
  }

  /** 仕入先の行を、番号の順に、まとまりが終わるまで押さえる。ないものは含めない（NFR7.5）。 */
  List<SupplierRecord> lockSuppliers(Collection<String> supplierIds) {
    return jdbc.sql(
            """
            /* catalog.lockSuppliers */
            SELECT * FROM supplier
            WHERE supplier_id IN (:supplierIds)
            ORDER BY supplier_id COLLATE "C"
            FOR UPDATE
            """)
        .param("supplierIds", supplierIds)
        .query((row, number) -> supplierOf(row))
        .list();
  }

  int countSuppliers(boolean includesStopped) {
    return jdbc.sql(
            "/* catalog.countSuppliers */ SELECT count(*) FROM supplier"
                + " WHERE is_active OR :includesStopped")
        .param("includesStopped", includesStopped)
        .query(Integer.class)
        .single();
  }

  List<SupplierSummary> listSuppliers(boolean includesStopped, int offset, int limit) {
    return jdbc.sql(
            """
            /* catalog.listSuppliers */
            SELECT s.*, i.item_count, i.stopped_count
            FROM supplier s,
              LATERAL (
                SELECT count(*) AS item_count, count(*) FILTER (WHERE NOT is_active) AS stopped_count
                FROM item WHERE supplier_id = s.supplier_id) i
            WHERE s.is_active OR :includesStopped
            ORDER BY s.name COLLATE "ja-x-icu", s.supplier_id COLLATE "C"
            LIMIT :limit OFFSET :offset
            """)
        .param("includesStopped", includesStopped)
        .param("limit", limit)
        .param("offset", offset)
        .query((row, number) ->
            new SupplierSummary(
                supplierOf(row), row.getInt("item_count"), row.getInt("stopped_count")))
        .list();
  }

  /** その仕入先を使う、停止していない単品。1 つもなければ空。 */
  Optional<ItemsInUse> findActiveItemsOf(String supplierId) {
    return jdbc.sql(
            """
            /* catalog.findActiveItemsOf */
            SELECT item_code, name, count(*) OVER () - 1 AS others FROM item
            WHERE supplier_id = :supplierId AND is_active
            ORDER BY item_code
            LIMIT 1
            """)
        .param("supplierId", supplierId)
        .query((row, number) ->
            new ItemsInUse(row.getString("item_code"), row.getString("name"), row.getInt("others")))
        .optional();
  }

  /** その仕入先より前に並ぶ数。登録した後に、その行があるページを開くため。 */
  int positionOfSupplier(boolean includesStopped, String supplierId) {
    return jdbc.sql(
            """
            /* catalog.positionOfSupplier */
            SELECT count(*) FROM supplier s, supplier target
            WHERE target.supplier_id = :supplierId
              AND (s.is_active OR :includesStopped)
              AND (s.name COLLATE "ja-x-icu", s.supplier_id COLLATE "C")
                < (target.name COLLATE "ja-x-icu", target.supplier_id COLLATE "C")
            """)
        .param("supplierId", supplierId)
        .param("includesStopped", includesStopped)
        .query(Integer.class)
        .single();
  }

  // ---- 単品 ----

  boolean insertItem(ItemRecord item) {
    return jdbc.sql(
                """
                /* catalog.insertItem */
                INSERT INTO item
                  (item_code, name, supplier_id, shelf_life_days, lead_time_days, purchase_unit,
                   is_active, is_used, version, updated_by, updated_at)
                VALUES
                  (:itemCode, :name, :supplierId, :shelfLifeDays, :leadTimeDays, :purchaseUnit,
                   :isActive, :isUsed, :version, :updatedBy, :updatedAt)
                ON CONFLICT (item_code) DO NOTHING
                """)
            .params(parametersOf(item))
            .update()
        == 1;
  }

  boolean updateItem(ItemRecord item, int readVersion) {
    return jdbc.sql(
                """
                /* catalog.updateItem */
                UPDATE item
                SET name = :name, supplier_id = :supplierId, shelf_life_days = :shelfLifeDays,
                    lead_time_days = :leadTimeDays, purchase_unit = :purchaseUnit,
                    version = version + 1, updated_by = :updatedBy, updated_at = :updatedAt
                WHERE item_code = :itemCode AND version = :readVersion
                """)
            .params(parametersOf(item))
            .param("readVersion", readVersion)
            .update()
        == 1;
  }

  Optional<ItemRecord> findItem(String itemCode) {
    return jdbc.sql("/* catalog.findItem */ SELECT * FROM item WHERE item_code = :itemCode")
        .param("itemCode", itemCode)
        .query((row, number) -> itemRecordOf(row))
        .optional();
  }

  /** 単品の行を、まとまりが終わるまで押さえてから読む。仕入先を先に押さえておく（NFR7.5）。 */
  Optional<ItemRecord> lockItem(String itemCode) {
    return jdbc.sql(
            "/* catalog.lockItem */ SELECT * FROM item WHERE item_code = :itemCode FOR UPDATE")
        .param("itemCode", itemCode)
        .query((row, number) -> itemRecordOf(row))
        .optional();
  }

  int countItems(boolean includesStopped) {
    return jdbc.sql(
            "/* catalog.countItems */ SELECT count(*) FROM item WHERE is_active OR :includesStopped")
        .param("includesStopped", includesStopped)
        .query(Integer.class)
        .single();
  }

  int positionOfItem(boolean includesStopped, String itemCode) {
    return jdbc.sql(
            "/* catalog.positionOfItem */ SELECT count(*) FROM item"
                + " WHERE item_code < :itemCode AND (is_active OR :includesStopped)")
        .param("itemCode", itemCode)
        .param("includesStopped", includesStopped)
        .query(Integer.class)
        .single();
  }

  List<Item> listItems(boolean includesStopped, int offset, int limit) {
    return jdbc.sql(
            """
            /* catalog.listItems */
            SELECT i.*, s.name AS supplier_name, s.contact AS supplier_contact
            FROM item i JOIN supplier s USING (supplier_id)
            WHERE i.is_active OR :includesStopped
            ORDER BY i.item_code
            LIMIT :limit OFFSET :offset
            """)
        .param("includesStopped", includesStopped)
        .param("limit", limit)
        .param("offset", offset)
        .query((row, number) -> itemOf(row))
        .list();
  }

  /** コードの順に読む。codes が null なら全部。ないコードは含めない。 */
  List<Item> readItems(@Nullable Collection<String> codes) {
    if (codes != null && codes.isEmpty()) {
      return List.of();
    }
    var condition = codes == null ? "" : "WHERE i.item_code IN (:codes)";
    return jdbc.sql(
            """
            /* catalog.readItems */
            SELECT i.*, s.name AS supplier_name, s.contact AS supplier_contact
            FROM item i JOIN supplier s USING (supplier_id)
            %s
            ORDER BY i.item_code
            """
                .formatted(condition))
        .params(codes == null ? Map.of() : Map.of("codes", codes))
        .query((row, number) -> itemOf(row))
        .list();
  }

  /** 単品の行を、コードの順に、まとまりが終わるまで押さえる。 */
  List<LockedItem> lockItems(Collection<String> itemCodes) {
    if (itemCodes.isEmpty()) {
      return List.of();
    }
    return jdbc.sql(
            """
            /* catalog.lockItems */
            SELECT item_code, shelf_life_days, is_active FROM item
            WHERE item_code IN (:codes)
            ORDER BY item_code
            FOR UPDATE
            """)
        .param("codes", itemCodes)
        .query((row, number) ->
            new LockedItem(
                row.getString("item_code"),
                row.getInt("shelf_life_days"),
                row.getBoolean("is_active")))
        .list();
  }

  // ---- 商品 ----

  boolean insertProduct(ProductRecord product) {
    var inserted =
        jdbc.sql(
                    """
                    /* catalog.insertProduct */
                    INSERT INTO product
                      (product_code, name, description, price_including_tax,
                       photo, photo_description,
                       is_active, is_used, version, updated_by, updated_at)
                    VALUES
                      (:productCode, :name, :description, :priceIncludingTax,
                       :photo, :photoDescription,
                       :isActive, :isUsed, :version, :updatedBy, :updatedAt)
                    ON CONFLICT (product_code) DO NOTHING
                    """)
                .params(parametersOf(product))
                .param("photo", product.photo())
                .param("photoDescription", product.photoDescription())
                .update()
            == 1;
    if (inserted) {
      insertRecipe(product);
    }
    return inserted;
  }

  boolean updateProduct(ProductRecord product, int readVersion) {
    var updated =
        jdbc.sql(
                    """
                    /* catalog.updateProduct */
                    UPDATE product
                    SET name = :name, description = :description,
                        price_including_tax = :priceIncludingTax,
                        photo = :photo, photo_description = :photoDescription,
                        version = version + 1, updated_by = :updatedBy, updated_at = :updatedAt
                    WHERE product_code = :productCode AND version = :readVersion
                    """)
                .params(parametersOf(product))
                .param("photo", product.photo())
                .param("photoDescription", product.photoDescription())
                .param("readVersion", readVersion)
                .update()
            == 1;
    if (updated) {
      deleteRecipe(product.productCode());
      insertRecipe(product);
    }
    return updated;
  }

  private void insertRecipe(ProductRecord product) {
    var lineNumber = 1;
    for (var line : product.recipe()) {
      jdbc.sql(
              """
              /* catalog.insertRecipeLine */
              INSERT INTO product_recipe_line (product_code, line_no, item_code, quantity)
              VALUES (:productCode, :lineNumber, :itemCode, :quantity)
              """)
          .param("productCode", product.productCode())
          .param("lineNumber", lineNumber++)
          .param("itemCode", line.itemCode())
          .param("quantity", line.quantity())
          .update();
    }
  }

  Optional<ProductRecord> findProduct(String productCode) {
    return withRecipes(
            jdbc.sql(
                    "/* catalog.findProduct */ SELECT * FROM product"
                        + " WHERE product_code = :productCode")
                .param("productCode", productCode)
                .query((row, number) -> productOf(row))
                .list())
        .stream()
        .findFirst();
  }

  /**
   * 商品の行を、まとまりが終わるまで押さえてから読む。単品を先に押さえておく（NFR7.5）。
   *
   * <p>押さえ方は 2 つ（K4 の lockProduct）。共有は、使われた印がある商品を読むとき。更新は、変えるとき。
   */
  Optional<ProductRecord> lockProduct(String productCode, LockMode mode) {
    var clause = mode == LockMode.SHARED ? "FOR SHARE" : "FOR UPDATE";
    return withRecipes(
            jdbc.sql(
                    "/* catalog.lockProduct */ SELECT * FROM product"
                        + " WHERE product_code = :productCode "
                        + clause)
                .param("productCode", productCode)
                .query((row, number) -> productOf(row))
                .list())
        .stream()
        .findFirst();
  }

  int countProducts(boolean includesStopped) {
    return jdbc.sql(
            "/* catalog.countProducts */ SELECT count(*) FROM product"
                + " WHERE is_active OR :includesStopped")
        .param("includesStopped", includesStopped)
        .query(Integer.class)
        .single();
  }

  int positionOfProduct(boolean includesStopped, String productCode) {
    return jdbc.sql(
            "/* catalog.positionOfProduct */ SELECT count(*) FROM product"
                + " WHERE product_code < :productCode AND (is_active OR :includesStopped)")
        .param("productCode", productCode)
        .param("includesStopped", includesStopped)
        .query(Integer.class)
        .single();
  }

  List<ProductRecord> listProducts(boolean includesStopped, int offset, int limit) {
    return withRecipes(
        jdbc.sql(
                "/* catalog.listProducts */ SELECT * FROM product"
                    + " WHERE is_active OR :includesStopped"
                    + " ORDER BY product_code LIMIT :limit OFFSET :offset")
            .param("includesStopped", includesStopped)
            .param("limit", limit)
            .param("offset", offset)
            .query((row, number) -> productOf(row))
            .list());
  }

  /** コードの順に読む。codes が null なら全部。ないコードは含めない。 */
  List<ProductRecord> readProducts(@Nullable Collection<String> codes) {
    if (codes != null && codes.isEmpty()) {
      return List.of();
    }
    var condition = codes == null ? "" : "WHERE product_code IN (:codes)";
    return withRecipes(
        jdbc.sql(
                "/* catalog.readProducts */ SELECT * FROM product %s ORDER BY product_code"
                    .formatted(condition))
            .params(codes == null ? Map.of() : Map.of("codes", codes))
            .query((row, number) -> productOf(row))
            .list());
  }

  /** 商品も、構成のすべての単品も、停止していないもの（BR8.5）。 */
  List<ProductRecord> readOrderableProducts() {
    return withRecipes(
        jdbc.sql(
                """
                /* catalog.readOrderableProducts */
                SELECT * FROM product p
                WHERE p.is_active AND NOT EXISTS (
                  SELECT 1 FROM product_recipe_line l JOIN item i USING (item_code)
                  WHERE l.product_code = p.product_code AND NOT i.is_active)
                ORDER BY p.product_code
                """)
            .query((row, number) -> productOf(row))
            .list());
  }

  /** その単品を構成に使う、停止していない商品（BR8.4）。 */
  List<ProductRecord> readActiveProductsUsing(String itemCode) {
    return withRecipes(
        jdbc.sql(
                """
                /* catalog.readActiveProductsUsing */
                SELECT p.* FROM product p JOIN product_recipe_line l USING (product_code)
                WHERE l.item_code = :itemCode AND p.is_active
                ORDER BY p.product_code
                """)
            .param("itemCode", itemCode)
            .query((row, number) -> productOf(row))
            .list());
  }

  /** 構成を 1 回の問い合わせでまとめて読む。 */
  private List<ProductRecord> withRecipes(List<ProductRecord> products) {
    if (products.isEmpty()) {
      return products;
    }
    var recipes = new HashMap<String, List<RecipeLine>>();
    jdbc.sql(
            """
            /* catalog.readRecipes */
            SELECT product_code, item_code, quantity FROM product_recipe_line
            WHERE product_code IN (:codes)
            ORDER BY product_code, line_no
            """)
        .param("codes", products.stream().map(ProductRecord::productCode).toList())
        .query(row -> {
          recipes
              .computeIfAbsent(row.getString("product_code"), code -> new java.util.ArrayList<>())
              .add(new RecipeLine(row.getString("item_code"), row.getInt("quantity")));
        });
    return products.stream()
        .map(product -> product.withRecipe(recipes.getOrDefault(product.productCode(), List.of())))
        .toList();
  }

  // ---- 停止と削除 ----

  /** 停止中かどうかを変え、版を 1 増やす。行を押さえて、確かめた後に呼ぶ。 */
  void setActive(CatalogKind kind, String code, boolean isActive, String staffId, Instant now) {
    var sql =
        switch (kind) {
          case SUPPLIER ->
              "/* catalog.setSupplierActive */ UPDATE supplier SET is_active = :isActive,"
                  + " version = version + 1, updated_by = :staffId, updated_at = :now"
                  + " WHERE supplier_id = :code";
          case ITEM ->
              "/* catalog.setItemActive */ UPDATE item SET is_active = :isActive,"
                  + " version = version + 1, updated_by = :staffId, updated_at = :now"
                  + " WHERE item_code = :code";
          case PRODUCT ->
              "/* catalog.setProductActive */ UPDATE product SET is_active = :isActive,"
                  + " version = version + 1, updated_by = :staffId, updated_at = :now"
                  + " WHERE product_code = :code";
        };
    jdbc.sql(sql)
        .param("code", code)
        .param("isActive", isActive)
        .param("staffId", staffId)
        .param("now", SqlTime.toSql(now))
        .update();
  }

  /** 行を消す。商品なら構成も消す。行を押さえて、使われていないことを確かめた後に呼ぶ。 */
  void delete(CatalogKind kind, String code) {
    var sql =
        switch (kind) {
          case SUPPLIER ->
              "/* catalog.deleteSupplier */ DELETE FROM supplier WHERE supplier_id = :code";
          case ITEM -> "/* catalog.deleteItem */ DELETE FROM item WHERE item_code = :code";
          case PRODUCT -> {
            deleteRecipe(code);
            yield "/* catalog.deleteProduct */ DELETE FROM product WHERE product_code = :code";
          }
        };
    jdbc.sql(sql).param("code", code).update();
  }

  private void deleteRecipe(String productCode) {
    jdbc.sql(
            "/* catalog.deleteRecipe */ DELETE FROM product_recipe_line"
                + " WHERE product_code = :productCode")
        .param("productCode", productCode)
        .update();
  }

  // ---- 使われた印 ----

  /** 印を付ける。何度付けても同じで、版は増やさない。 */
  void markUsed(CatalogKind kind, String code) {
    var sql =
        switch (kind) {
          case SUPPLIER ->
              "/* catalog.markSupplierUsed */ UPDATE supplier SET is_used = true"
                  + " WHERE supplier_id = :code AND NOT is_used";
          case ITEM ->
              "/* catalog.markItemUsed */ UPDATE item SET is_used = true"
                  + " WHERE item_code = :code AND NOT is_used";
          case PRODUCT ->
              "/* catalog.markProductUsed */ UPDATE product SET is_used = true"
                  + " WHERE product_code = :code AND NOT is_used";
        };
    jdbc.sql(sql).param("code", code).update();
  }

  // ---- 行と値の対応 ----

  private static SupplierRecord supplierOf(ResultSet row) throws SQLException {
    return new SupplierRecord(
        row.getString("supplier_id"),
        row.getString("name"),
        row.getString("contact"),
        row.getBoolean("is_active"),
        row.getBoolean("is_used"),
        row.getInt("version"),
        row.getString("updated_by"),
        SqlTime.required(row, "updated_at"));
  }

  private static ItemRecord itemRecordOf(ResultSet row) throws SQLException {
    return new ItemRecord(
        row.getString("item_code"),
        row.getString("name"),
        row.getString("supplier_id"),
        row.getInt("shelf_life_days"),
        row.getInt("lead_time_days"),
        row.getInt("purchase_unit"),
        row.getBoolean("is_active"),
        row.getBoolean("is_used"),
        row.getInt("version"),
        row.getString("updated_by"),
        SqlTime.required(row, "updated_at"));
  }

  private static Item itemOf(ResultSet row) throws SQLException {
    return new Item(
        row.getString("item_code"),
        row.getString("name"),
        row.getString("supplier_id"),
        row.getString("supplier_name"),
        row.getString("supplier_contact"),
        row.getInt("shelf_life_days"),
        row.getInt("lead_time_days"),
        row.getInt("purchase_unit"),
        row.getBoolean("is_active"));
  }

  private static ProductRecord productOf(ResultSet row) throws SQLException {
    return new ProductRecord(
        row.getString("product_code"),
        row.getString("name"),
        row.getString("description"),
        row.getInt("price_including_tax"),
        List.of(),
        row.getString("photo"),
        row.getString("photo_description"),
        row.getBoolean("is_active"),
        row.getBoolean("is_used"),
        row.getInt("version"),
        row.getString("updated_by"),
        SqlTime.required(row, "updated_at"));
  }

  private static Map<String, Object> parametersOf(SupplierRecord supplier) {
    return Map.of(
        "supplierId", supplier.supplierId(),
        "name", supplier.name(),
        "contact", supplier.contact(),
        "isActive", supplier.isActive(),
        "isUsed", supplier.isUsed(),
        "version", supplier.version(),
        "updatedBy", supplier.updatedBy(),
        "updatedAt", SqlTime.toSql(supplier.updatedAt()));
  }

  private static Map<String, Object> parametersOf(ItemRecord item) {
    return Map.ofEntries(
        Map.entry("itemCode", item.itemCode()),
        Map.entry("name", item.name()),
        Map.entry("supplierId", item.supplierId()),
        Map.entry("shelfLifeDays", item.shelfLifeDays()),
        Map.entry("leadTimeDays", item.leadTimeDays()),
        Map.entry("purchaseUnit", item.purchaseUnit()),
        Map.entry("isActive", item.isActive()),
        Map.entry("isUsed", item.isUsed()),
        Map.entry("version", item.version()),
        Map.entry("updatedBy", item.updatedBy()),
        Map.entry("updatedAt", SqlTime.toSql(item.updatedAt())));
  }

  private static Map<String, Object> parametersOf(ProductRecord product) {
    return Map.of(
        "productCode", product.productCode(),
        "name", product.name(),
        "description", product.description(),
        "priceIncludingTax", product.priceIncludingTax(),
        "isActive", product.isActive(),
        "isUsed", product.isUsed(),
        "version", product.version(),
        "updatedBy", product.updatedBy(),
        "updatedAt", SqlTime.toSql(product.updatedAt()));
  }
}
