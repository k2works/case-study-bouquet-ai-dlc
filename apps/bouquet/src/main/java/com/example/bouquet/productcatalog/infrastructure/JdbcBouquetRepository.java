package com.example.bouquet.productcatalog.infrastructure;

import com.example.bouquet.productcatalog.domain.Bouquet;
import com.example.bouquet.productcatalog.domain.BouquetPhoto;
import com.example.bouquet.productcatalog.domain.BouquetRepository;
import com.example.bouquet.productcatalog.domain.PhotoFormat;
import com.example.bouquet.productcatalog.domain.RecipeLine;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 花束と構成と写真を H2 の表に保存する。登録した順の番号は、H2 が付ける。 */
@Repository
public class JdbcBouquetRepository implements BouquetRepository {

  /** 送り直しの印の重なりを断る制約（RD27）。 */
  static final String SUBMISSION_KEY_UNIQUE = "bouquet_submission_key_unique";

  /** 写真は、中身を除いた列だけを、花束と一緒に読む（PD13）。 */
  private static final String SELECT =
      """
      SELECT b.bouquet_id, b.name, b.price, b.listed, b.changed_at, b.version,
             p.format, p.byte_size, p.width, p.height, p.description
        FROM bouquet b LEFT JOIN bouquet_photo p ON p.bouquet_id = b.bouquet_id
      """;

  private static final String BOUQUET_ID = "bouquetId";

  private final JdbcClient client;

  /** 保存先とのつなぎを受け取る。 */
  public JdbcBouquetRepository(JdbcClient client) {
    this.client = client;
  }

  /** 花束と構成を 1 回ずつ読む。花束ごとに読み直さない（PD1）。 */
  @Override
  public List<Bouquet> findAll() {
    Map<String, List<RecipeLine>> recipes = recipes("");
    return client
        .sql(SELECT + " ORDER BY b.registered_order")
        .query((row, number) -> bouquet(row, recipes))
        .list();
  }

  @Override
  public Optional<Bouquet> find(String bouquetId) {
    Map<String, List<RecipeLine>> recipes = recipes(bouquetId);
    return client
        .sql(SELECT + " WHERE b.bouquet_id = :bouquetId")
        .param(BOUQUET_ID, bouquetId)
        .query((row, number) -> bouquet(row, recipes))
        .optional();
  }

  @Override
  public Optional<Bouquet> findBySubmissionKey(String submissionKey) {
    Optional<String> bouquetId =
        client
            .sql("SELECT bouquet_id FROM bouquet WHERE submission_key = :key")
            .param("key", submissionKey)
            .query(String.class)
            .optional();
    return bouquetId.flatMap(this::find);
  }

  @Override
  public Optional<Bouquet> lock(String bouquetId, Optional<Duration> wait) {
    Optional<String> locked =
        RowLocks.locking(() ->
            client
                .sql(
                    "SELECT bouquet_id FROM bouquet WHERE bouquet_id = :bouquetId"
                        + RowLocks.forUpdate(wait))
                .param(BOUQUET_ID, bouquetId)
                .query(String.class)
                .optional());
    return locked.flatMap(this::find);
  }

  @Override
  public boolean add(Bouquet bouquet, Optional<byte[]> photoBytes, String submissionKey) {
    try {
      client
          .sql(
              """
              INSERT INTO bouquet (bouquet_id, name, price, listed, changed_at, submission_key, version)
              VALUES (:bouquetId, :name, :price, :listed, :changedAt, :submissionKey, :version)
              """)
          .param(BOUQUET_ID, bouquet.bouquetId())
          .param("name", bouquet.name())
          .param("price", bouquet.price())
          .param("listed", bouquet.listed())
          .param("changedAt", bouquet.changedAt().orElse(null))
          .param("submissionKey", submissionKey.isEmpty() ? null : submissionKey)
          .param("version", bouquet.version())
          .update();
    } catch (DuplicateKeyException duplicate) {
      if (!RowLocks.violates(duplicate, SUBMISSION_KEY_UNIQUE)) {
        throw duplicate;
      }
      return false;
    }
    addLines(bouquet);
    writePhoto(bouquet, photoBytes);
    return true;
  }

  @Override
  public void update(Bouquet bouquet, Optional<byte[]> photoBytes) {
    client
        .sql(
            """
            UPDATE bouquet
               SET name = :name, price = :price, listed = :listed, changed_at = :changedAt,
                   version = :version
             WHERE bouquet_id = :bouquetId
            """)
        .param(BOUQUET_ID, bouquet.bouquetId())
        .param("name", bouquet.name())
        .param("price", bouquet.price())
        .param("listed", bouquet.listed())
        .param("changedAt", bouquet.changedAt().orElse(null))
        .param("version", bouquet.version())
        .update();
    deleteFrom("recipe_line", bouquet.bouquetId());
    addLines(bouquet);
    if (photoBytes.isPresent() || bouquet.photo().isEmpty()) {
      deleteFrom("bouquet_photo", bouquet.bouquetId());
      writePhoto(bouquet, photoBytes);
    } else {
      client
          .sql("UPDATE bouquet_photo SET description = :description WHERE bouquet_id = :bouquetId")
          .param(BOUQUET_ID, bouquet.bouquetId())
          .param("description", bouquet.photo().get().description())
          .update();
    }
  }

  @Override
  public void remove(String bouquetId) {
    RowLocks.requireTransaction();
    deleteFrom("bouquet_photo", bouquetId);
    deleteFrom("recipe_line", bouquetId);
    deleteFrom("bouquet", bouquetId);
  }

  @Override
  public Optional<byte[]> photoBytes(String bouquetId) {
    return client
        .sql("SELECT bytes FROM bouquet_photo WHERE bouquet_id = :bouquetId")
        .param(BOUQUET_ID, bouquetId)
        .query((row, number) -> row.getBytes("bytes"))
        .optional();
  }

  @Override
  public List<String> namesUsing(String materialId) {
    return client
        .sql(
            """
            SELECT b.name
              FROM bouquet b JOIN recipe_line r ON r.bouquet_id = b.bouquet_id
             WHERE r.material_id = :materialId
             ORDER BY b.registered_order
            """)
        .param("materialId", materialId)
        .query(String.class)
        .list();
  }

  private void addLines(Bouquet bouquet) {
    for (int lineNo = 0; lineNo < bouquet.recipe().size(); lineNo++) {
      RecipeLine line = bouquet.recipe().get(lineNo);
      client
          .sql(
              """
              INSERT INTO recipe_line (bouquet_id, line_no, material_id, quantity)
              VALUES (:bouquetId, :lineNo, :materialId, :quantity)
              """)
          .param(BOUQUET_ID, bouquet.bouquetId())
          .param("lineNo", lineNo)
          .param("materialId", line.materialId())
          .param("quantity", line.quantity())
          .update();
    }
  }

  private void writePhoto(Bouquet bouquet, Optional<byte[]> photoBytes) {
    if (bouquet.photo().isEmpty() || photoBytes.isEmpty()) {
      return;
    }
    BouquetPhoto photo = bouquet.photo().get();
    client
        .sql(
            """
            INSERT INTO bouquet_photo (bouquet_id, format, bytes, byte_size, width, height, description)
            VALUES (:bouquetId, :format, :bytes, :byteSize, :width, :height, :description)
            """)
        .param(BOUQUET_ID, bouquet.bouquetId())
        .param("format", photo.format().code())
        .param("bytes", photoBytes.get())
        .param("byteSize", photo.byteSize())
        .param("width", photo.width())
        .param("height", photo.height())
        .param("description", photo.description())
        .update();
  }

  private void deleteFrom(String table, String bouquetId) {
    client
        .sql("DELETE FROM " + table + " WHERE bouquet_id = :bouquetId")
        .param(BOUQUET_ID, bouquetId)
        .update();
  }

  /** 構成の行を、花束ごとにまとめて読む。番号を渡せば、その花束の分だけ。 */
  private Map<String, List<RecipeLine>> recipes(String bouquetId) {
    Map<String, List<RecipeLine>> recipes = new HashMap<>();
    String where = bouquetId.isEmpty() ? "" : " WHERE bouquet_id = :bouquetId";
    client
        .sql(
            "SELECT bouquet_id, material_id, quantity FROM recipe_line"
                + where
                + " ORDER BY bouquet_id, line_no")
        .params(bouquetId.isEmpty() ? Map.of() : Map.of(BOUQUET_ID, bouquetId))
        .query(row -> {
          recipes
              .computeIfAbsent(row.getString("bouquet_id"), _ -> new ArrayList<>())
              .add(new RecipeLine(row.getString("material_id"), row.getInt("quantity")));
        });
    return recipes;
  }

  private static Bouquet bouquet(ResultSet row, Map<String, List<RecipeLine>> recipes)
      throws SQLException {
    String bouquetId = row.getString("bouquet_id");
    return new Bouquet(
        bouquetId,
        row.getString("name"),
        row.getInt("price"),
        recipes.getOrDefault(bouquetId, List.of()),
        row.getBoolean("listed"),
        photo(row),
        Optional.ofNullable(row.getObject("changed_at", OffsetDateTime.class)),
        row.getInt("version"));
  }

  private static Optional<BouquetPhoto> photo(ResultSet row) throws SQLException {
    String format = row.getString("format");
    if (format == null) {
      return Optional.empty();
    }
    return Optional.of(
        new BouquetPhoto(
            PhotoFormat.valueOf(format.toUpperCase(Locale.ROOT)),
            row.getInt("byte_size"),
            row.getInt("width"),
            row.getInt("height"),
            row.getString("description")));
  }
}
