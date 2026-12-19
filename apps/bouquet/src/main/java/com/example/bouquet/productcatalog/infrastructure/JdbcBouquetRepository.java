package com.example.bouquet.productcatalog.infrastructure;

import com.example.bouquet.productcatalog.domain.Bouquet;
import com.example.bouquet.productcatalog.domain.BouquetRepository;
import com.example.bouquet.productcatalog.domain.RecipeLine;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 花束と構成を H2 の表に保存する。登録した順の番号は、H2 が付ける。 */
@Repository
public class JdbcBouquetRepository implements BouquetRepository {

  private final JdbcClient client;

  /** 保存先とのつなぎを受け取る。 */
  public JdbcBouquetRepository(JdbcClient client) {
    this.client = client;
  }

  /** 花束と構成を 1 回ずつ読む。花束ごとに読み直さない（PD1）。 */
  @Override
  public List<Bouquet> findAll() {
    Map<String, List<RecipeLine>> recipes = recipes();
    return client
        .sql(
            """
            SELECT bouquet_id, name, price, listed, version
              FROM bouquet
             ORDER BY registered_order
            """)
        .query((row, number) ->
            new Bouquet(
                row.getString("bouquet_id"),
                row.getString("name"),
                row.getInt("price"),
                recipes.getOrDefault(row.getString("bouquet_id"), List.of()),
                row.getBoolean("listed"),
                row.getInt("version")))
        .list();
  }

  @Override
  public void add(Bouquet bouquet) {
    client
        .sql(
            """
            INSERT INTO bouquet (bouquet_id, name, price, listed, version)
            VALUES (:bouquetId, :name, :price, :listed, :version)
            """)
        .param("bouquetId", bouquet.bouquetId())
        .param("name", bouquet.name())
        .param("price", bouquet.price())
        .param("listed", bouquet.listed())
        .param("version", bouquet.version())
        .update();
    for (int lineNo = 0; lineNo < bouquet.recipe().size(); lineNo++) {
      addLine(bouquet.bouquetId(), lineNo, bouquet.recipe().get(lineNo));
    }
  }

  private void addLine(String bouquetId, int lineNo, RecipeLine line) {
    client
        .sql(
            """
            INSERT INTO recipe_line (bouquet_id, line_no, material_id, quantity)
            VALUES (:bouquetId, :lineNo, :materialId, :quantity)
            """)
        .param("bouquetId", bouquetId)
        .param("lineNo", lineNo)
        .param("materialId", line.materialId())
        .param("quantity", line.quantity())
        .update();
  }

  private Map<String, List<RecipeLine>> recipes() {
    Map<String, List<RecipeLine>> recipes = new HashMap<>();
    client
        .sql(
            """
            SELECT bouquet_id, material_id, quantity
              FROM recipe_line
             ORDER BY bouquet_id, line_no
            """)
        .query(row -> {
          recipes
              .computeIfAbsent(row.getString("bouquet_id"), _ -> new ArrayList<>())
              .add(new RecipeLine(row.getString("material_id"), row.getInt("quantity")));
        });
    return recipes;
  }
}
