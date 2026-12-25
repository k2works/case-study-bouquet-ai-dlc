package com.example.bouquet.inventory.infrastructure;

import com.example.bouquet.inventory.domain.Lot;
import com.example.bouquet.inventory.domain.Stock;
import com.example.bouquet.inventory.domain.StockRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 現在の在庫を H2 の表に保存する。 */
@Repository
public class JdbcStockRepository implements StockRepository {

  private final JdbcClient client;

  /** 保存先とのつなぎを受け取る。 */
  public JdbcStockRepository(JdbcClient client) {
    this.client = client;
  }

  /** 版の番号と行が別の時点のものにならないように、1 回で読む。 */
  @Override
  public Optional<Stock> find(String materialId) {
    return client
        .sql(
            """
            SELECT s.material_id, s.counted_at, s.changed_at, s.version, l.arrived_on, l.quantity
              FROM stock s
              LEFT JOIN lot l ON l.material_id = s.material_id
             WHERE s.material_id = :materialId
            """)
        .param("materialId", materialId)
        .query(JdbcStockRepository::toStocks)
        .stream()
        .findFirst();
  }

  @Override
  public List<Stock> findAll() {
    return client
        .sql(
            """
            SELECT s.material_id, s.counted_at, s.changed_at, s.version, l.arrived_on, l.quantity
              FROM stock s
              LEFT JOIN lot l ON l.material_id = s.material_id
            """)
        .query(JdbcStockRepository::toStocks);
  }

  @Override
  public Optional<Stock> findForUpdate(String materialId) {
    client
        .sql("SELECT version FROM stock WHERE material_id = :materialId FOR UPDATE")
        .param("materialId", materialId)
        .query(Integer.class)
        .optional();
    return find(materialId);
  }

  /** 入荷分ごとの行を、花材ごとの在庫にまとめる。 */
  private static List<Stock> toStocks(ResultSet rows) throws SQLException {
    Map<String, Stock> stocks = new LinkedHashMap<>();
    while (rows.next()) {
      stocks.merge(rows.getString("material_id"), toStock(rows), JdbcStockRepository::joinLots);
    }
    return List.copyOf(stocks.values());
  }

  /** 1 つの行から読む。入荷分のない在庫では、入荷日が空になる。 */
  private static Stock toStock(ResultSet row) throws SQLException {
    LocalDate arrivedOn = row.getObject("arrived_on", LocalDate.class);
    return new Stock(
        row.getString("material_id"),
        arrivedOn == null ? List.of() : List.of(new Lot(arrivedOn, row.getInt("quantity"))),
        row.getObject("counted_at", OffsetDateTime.class),
        row.getObject("changed_at", OffsetDateTime.class),
        row.getInt("version"));
  }

  private static Stock joinLots(Stock first, Stock next) {
    return new Stock(
        first.materialId(),
        Stream.concat(first.lots().stream(), next.lots().stream()).toList(),
        first.countedAt(),
        first.changedAt(),
        first.version());
  }

  @Override
  public boolean replace(Stock next) {
    boolean replaced = next.version() == 1 ? addFirst(next) : updatePrevious(next);
    if (replaced) {
      client
          .sql("DELETE FROM lot WHERE material_id = :materialId")
          .param("materialId", next.materialId())
          .update();
      next.lots().forEach(lot -> addLot(next.materialId(), lot));
    }
    return replaced;
  }

  @Override
  public void remove(String materialId) {
    client
        .sql("DELETE FROM lot WHERE material_id = :materialId")
        .param("materialId", materialId)
        .update();
    client
        .sql("DELETE FROM stock WHERE material_id = :materialId")
        .param("materialId", materialId)
        .update();
  }

  /** 初めての記録を足す。ほかの人が先に足していれば、重なりの誤りになる。 */
  private boolean addFirst(Stock first) {
    try {
      client
          .sql(
              """
              INSERT INTO stock (material_id, counted_at, changed_at, version)
              VALUES (:materialId, :countedAt, :changedAt, :version)
              """)
          .param("materialId", first.materialId())
          .param("countedAt", first.countedAt())
          .param("changedAt", first.changedAt())
          .param("version", first.version())
          .update();
      return true;
    } catch (DuplicateKeyException alreadyAdded) {
      return false;
    }
  }

  /** 1 つ前の版のときだけ書き換える。ほかの人が先に変えていれば、合う行がない。 */
  private boolean updatePrevious(Stock next) {
    return client
            .sql(
                """
                UPDATE stock
                   SET counted_at = :countedAt, changed_at = :changedAt, version = :version
                 WHERE material_id = :materialId AND version = :previousVersion
                """)
            .param("countedAt", next.countedAt())
            .param("changedAt", next.changedAt())
            .param("version", next.version())
            .param("materialId", next.materialId())
            .param("previousVersion", next.version() - 1)
            .update()
        == 1;
  }

  private void addLot(String materialId, Lot lot) {
    client
        .sql(
            """
            INSERT INTO lot (material_id, arrived_on, quantity)
            VALUES (:materialId, :arrivedOn, :quantity)
            """)
        .param("materialId", materialId)
        .param("arrivedOn", lot.arrivedOn())
        .param("quantity", lot.quantity())
        .update();
  }
}
