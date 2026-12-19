package bouquet.catalog;

import bouquet.shared.database.SqlTime;
import java.sql.ResultSet;
import java.sql.SQLException;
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

  int countSuppliers() {
    return jdbc.sql("/* catalog.countSuppliers */ SELECT count(*) FROM supplier")
        .query(Integer.class)
        .single();
  }

  List<SupplierSummary> listSuppliers(int offset, int limit) {
    return jdbc.sql(
            """
            /* catalog.listSuppliers */
            SELECT s.*, (SELECT count(*) FROM item i WHERE i.supplier_id = s.supplier_id) AS item_count
            FROM supplier s
            ORDER BY s.name COLLATE "ja-x-icu", s.supplier_id COLLATE "C"
            LIMIT :limit OFFSET :offset
            """)
        .param("limit", limit)
        .param("offset", offset)
        .query((row, number) -> new SupplierSummary(supplierOf(row), row.getInt("item_count")))
        .list();
  }

  /** その仕入先より前に並ぶ数。登録した後に、その行があるページを開くため。 */
  int positionOfSupplier(String supplierId) {
    return jdbc.sql(
            """
            /* catalog.positionOfSupplier */
            SELECT count(*) FROM supplier s, supplier target
            WHERE target.supplier_id = :supplierId
              AND (s.name COLLATE "ja-x-icu", s.supplier_id COLLATE "C")
                < (target.name COLLATE "ja-x-icu", target.supplier_id COLLATE "C")
            """)
        .param("supplierId", supplierId)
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

  int countItems() {
    return jdbc.sql("/* catalog.countItems */ SELECT count(*) FROM item")
        .query(Integer.class)
        .single();
  }

  int positionOfItem(String itemCode) {
    return jdbc.sql(
            "/* catalog.positionOfItem */ SELECT count(*) FROM item WHERE item_code < :itemCode")
        .param("itemCode", itemCode)
        .query(Integer.class)
        .single();
  }

  List<Item> listItems(int offset, int limit) {
    return jdbc.sql(
            """
            /* catalog.listItems */
            SELECT i.*, s.name AS supplier_name, s.contact AS supplier_contact
            FROM item i JOIN supplier s USING (supplier_id)
            ORDER BY i.item_code
            LIMIT :limit OFFSET :offset
            """)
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
            SELECT item_code, shelf_life_days FROM item
            WHERE item_code IN (:codes)
            ORDER BY item_code
            FOR UPDATE
            """)
        .param("codes", itemCodes)
        .query((row, number) ->
            new LockedItem(row.getString("item_code"), row.getInt("shelf_life_days")))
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
                       is_active, is_used, version, updated_by, updated_at)
                    VALUES
                      (:productCode, :name, :description, :priceIncludingTax,
                       :isActive, :isUsed, :version, :updatedBy, :updatedAt)
                    ON CONFLICT (product_code) DO NOTHING
                    """)
                .params(parametersOf(product))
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
                        version = version + 1, updated_by = :updatedBy, updated_at = :updatedAt
                    WHERE product_code = :productCode AND version = :readVersion
                    """)
                .params(parametersOf(product))
                .param("readVersion", readVersion)
                .update()
            == 1;
    if (updated) {
      jdbc.sql(
              "/* catalog.deleteRecipe */ DELETE FROM product_recipe_line"
                  + " WHERE product_code = :productCode")
          .param("productCode", product.productCode())
          .update();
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

  int countProducts() {
    return jdbc.sql("/* catalog.countProducts */ SELECT count(*) FROM product")
        .query(Integer.class)
        .single();
  }

  int positionOfProduct(String productCode) {
    return jdbc.sql(
            "/* catalog.positionOfProduct */ SELECT count(*) FROM product"
                + " WHERE product_code < :productCode")
        .param("productCode", productCode)
        .query(Integer.class)
        .single();
  }

  List<ProductRecord> listProducts(int offset, int limit) {
    return withRecipes(
        jdbc.sql(
                "/* catalog.listProducts */ SELECT * FROM product ORDER BY product_code"
                    + " LIMIT :limit OFFSET :offset")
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
