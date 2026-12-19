package com.example.bouquet.productcatalog.infrastructure;

import com.example.bouquet.productcatalog.domain.Material;
import com.example.bouquet.productcatalog.domain.MaterialRepository;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 花材を H2 の表に保存する。登録した順の番号は、H2 が付ける。 */
@Repository
public class JdbcMaterialRepository implements MaterialRepository {

  private final JdbcClient client;

  /** 保存先とのつなぎを受け取る。 */
  public JdbcMaterialRepository(JdbcClient client) {
    this.client = client;
  }

  @Override
  public List<Material> findAll() {
    return client
        .sql(
            """
            SELECT material_id, name, shelf_life_days, version
              FROM material
             ORDER BY registered_order
            """)
        .query((row, number) ->
            new Material(
                row.getString("material_id"),
                row.getString("name"),
                row.getInt("shelf_life_days"),
                row.getInt("version")))
        .list();
  }

  @Override
  public void add(Material material) {
    client
        .sql(
            """
            INSERT INTO material (material_id, name, shelf_life_days, version)
            VALUES (:materialId, :name, :shelfLifeDays, :version)
            """)
        .param("materialId", material.materialId())
        .param("name", material.name())
        .param("shelfLifeDays", material.shelfLifeDays())
        .param("version", material.version())
        .update();
  }
}
