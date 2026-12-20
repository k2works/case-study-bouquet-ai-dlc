package com.bouquet.catalog.internal;

import com.bouquet.catalog.BouquetSnapshot;
import com.bouquet.catalog.SaleStatus;
import com.bouquet.catalog.screen.ProductToChange;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 花束を、単品の名前を付けて読みます。件数が増えても、問い合わせは 1 回です（NFR1.4、NFR1.14）。 */
@Repository
class CatalogReader {

  private static final String SELECT_LINES =
      """
      select b.bouquet_id, b.name, b.price, b.sale_status, b.revision,
        c.item_id, i.name as item_name, c.quantity
      from catalog.bouquet b
        join catalog.bouquet_component c on c.bouquet_id = b.bouquet_id
        join catalog.item i on i.item_id = c.item_id
      """;

  private static final String IN_REGISTERED_ORDER = "order by b.bouquet_id, c.line_no";

  private final JdbcClient jdbc;

  CatalogReader(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** 販売中の花束を、登録した順に読みます（BR3.3）。 */
  List<BouquetSnapshot> onSaleBouquets() {
    return contentsOf(
        read(jdbc.sql(SELECT_LINES + "where b.sale_status = 'ON_SALE' " + IN_REGISTERED_ORDER)));
  }

  /** 販売停止も含めて、すべての花束を登録した順に読みます（BR15.1）。 */
  List<BouquetSnapshot> allBouquets() {
    return contentsOf(read(jdbc.sql(SELECT_LINES + IN_REGISTERED_ORDER)));
  }

  /** 販売停止も含めて、1 つの花束を読みます。 */
  Optional<BouquetSnapshot> findBouquet(long bouquetId) {
    return findBouquetToChange(bouquetId).map(ProductToChange::content);
  }

  /** 1 つの花束を、同じ時点の更新の回数と一緒に読みます（NFR8.24）。 */
  Optional<ProductToChange<BouquetSnapshot>> findBouquetToChange(long bouquetId) {
    return read(
            jdbc.sql(SELECT_LINES + "where b.bouquet_id = ? order by c.line_no").param(bouquetId))
        .stream()
        .findFirst();
  }

  /** 花束に使う単品のうち、最も長いリードタイムを読みます（BR3.5）。 */
  int longestLeadTimeDays(long bouquetId) {
    return jdbc.sql(
            """
            select max(i.lead_time_days) from catalog.bouquet_component c
              join catalog.item i on i.item_id = c.item_id
            where c.bouquet_id = ?
            """)
        .param(bouquetId)
        .query(Integer.class)
        .single();
  }

  private static List<BouquetSnapshot> contentsOf(List<ProductToChange<BouquetSnapshot>> found) {
    return found.stream().map(ProductToChange::content).toList();
  }

  private static List<ProductToChange<BouquetSnapshot>> read(JdbcClient.StatementSpec query) {
    Map<Long, List<Line>> linesByBouquet =
        query.query(CatalogReader::lineOf).list().stream()
            .collect(
                Collectors.groupingBy(Line::bouquetId, LinkedHashMap::new, Collectors.toList()));
    return linesByBouquet.values().stream().map(CatalogReader::bouquetOf).toList();
  }

  private static ProductToChange<BouquetSnapshot> bouquetOf(List<Line> lines) {
    Line first = lines.getFirst();
    return new ProductToChange<>(
        new BouquetSnapshot(
            first.bouquetId(),
            first.name(),
            first.price(),
            first.saleStatus(),
            lines.stream().map(Line::component).toList()),
        first.revision());
  }

  private static Line lineOf(ResultSet row, int rowNumber) throws SQLException {
    return new Line(
        row.getLong("bouquet_id"),
        row.getString("name"),
        row.getInt("price"),
        SaleStatus.valueOf(row.getString("sale_status")),
        row.getInt("revision"),
        new BouquetSnapshot.Component(
            row.getLong("item_id"), row.getString("item_name"), row.getInt("quantity")));
  }

  /** 問い合わせの結果の 1 行。花束の内容が、構成の行の数だけ繰り返されます。 */
  private record Line(
      long bouquetId,
      String name,
      int price,
      SaleStatus saleStatus,
      int revision,
      BouquetSnapshot.Component component) {}
}
