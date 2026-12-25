package com.example.bouquet.productcatalog.infrastructure;

import com.example.bouquet.productcatalog.domain.Material;
import com.example.bouquet.productcatalog.domain.MaterialRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 花材を H2 の表に保存する。登録した順の番号は、H2 が付ける。 */
@Repository
public class JdbcMaterialRepository implements MaterialRepository {

  /** 名前の重なりを断る制約（RD26）。 */
  static final String NAME_UNIQUE = "material_name_unique";

  private static final String SELECT =
      "SELECT material_id, name, shelf_life_days, changed_at, version FROM material";

  private final JdbcClient client;

  /** 保存先とのつなぎを受け取る。 */
  public JdbcMaterialRepository(JdbcClient client) {
    this.client = client;
  }

  @Override
  public List<Material> findAll() {
    return client
        .sql(SELECT + " ORDER BY registered_order")
        .query(JdbcMaterialRepository::material)
        .list();
  }

  @Override
  public Optional<Material> find(String materialId) {
    return client
        .sql(SELECT + " WHERE material_id = :materialId")
        .param("materialId", materialId)
        .query(JdbcMaterialRepository::material)
        .optional();
  }

  @Override
  public boolean add(Material material) {
    try {
      client
          .sql(
              """
              INSERT INTO material (material_id, name, shelf_life_days, changed_at, version)
              VALUES (:materialId, :name, :shelfLifeDays, :changedAt, :version)
              """)
          .param("materialId", material.materialId())
          .param("name", material.name())
          .param("shelfLifeDays", material.shelfLifeDays())
          .param("changedAt", material.changedAt().orElse(null))
          .param("version", material.version())
          .update();
      return true;
    } catch (DuplicateKeyException duplicate) {
      return refuseDuplicateName(duplicate);
    }
  }

  @Override
  public Optional<Material> lock(String materialId, Optional<Duration> wait) {
    return RowLocks.locking(() ->
        client
            .sql(SELECT + " WHERE material_id = :materialId" + RowLocks.forUpdate(wait))
            .param("materialId", materialId)
            .query(JdbcMaterialRepository::material)
            .optional());
  }

  @Override
  public boolean update(Material material) {
    try {
      client
          .sql(
              """
              UPDATE material
                 SET name = :name, shelf_life_days = :shelfLifeDays, changed_at = :changedAt,
                     version = :version
               WHERE material_id = :materialId
              """)
          .param("materialId", material.materialId())
          .param("name", material.name())
          .param("shelfLifeDays", material.shelfLifeDays())
          .param("changedAt", material.changedAt().orElse(null))
          .param("version", material.version())
          .update();
      return true;
    } catch (DuplicateKeyException duplicate) {
      return refuseDuplicateName(duplicate);
    }
  }

  @Override
  public void remove(String materialId) {
    RowLocks.requireTransaction();
    client
        .sql("DELETE FROM material WHERE material_id = :materialId")
        .param("materialId", materialId)
        .update();
  }

  @Override
  public boolean nameTaken(String name, String exceptMaterialId) {
    return client
            .sql("SELECT COUNT(*) FROM material WHERE name = :name AND material_id <> :except")
            .param("name", name)
            .param("except", exceptMaterialId)
            .query(Integer.class)
            .single()
        > 0;
  }

  /** 名前の制約に当たったときだけ、断ったことにする。ほかの制約は故障として出す。 */
  private static boolean refuseDuplicateName(DuplicateKeyException duplicate) {
    if (!RowLocks.violates(duplicate, NAME_UNIQUE)) {
      throw duplicate;
    }
    return false;
  }

  private static Material material(ResultSet row, int number) throws SQLException {
    return new Material(
        row.getString("material_id"),
        row.getString("name"),
        row.getInt("shelf_life_days"),
        Optional.ofNullable(row.getObject("changed_at", OffsetDateTime.class)),
        row.getInt("version"));
  }
}
