package bouquet.catalog;

import bouquet.shared.database.SqlTime;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 写真の情報の読み書き。中身は PhotoDirectory が持つ。 */
@Repository
class PhotoStore {
  private final JdbcClient jdbc;

  PhotoStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  void insertPhoto(String photoId, PhotoFormat format, Instant storedAt) {
    jdbc.sql(
            """
            /* catalog.insertPhoto */
            INSERT INTO product_photo (photo_id, format, stored_at)
            VALUES (:photoId, :format, :storedAt)
            """)
        .param("photoId", photoId)
        .param("format", format.code())
        .param("storedAt", SqlTime.toSql(storedAt))
        .update();
  }

  /** 商品から外れた時刻を入れる。31 日たつと片付けが消す。 */
  void detachPhoto(String photoId, Instant detachedAt) {
    jdbc.sql(
            "/* catalog.detachPhoto */ UPDATE product_photo SET detached_at = :detachedAt"
                + " WHERE photo_id = :photoId")
        .param("photoId", photoId)
        .param("detachedAt", SqlTime.toSql(detachedAt))
        .update();
  }

  /** 今、商品に付いている写真の形式。ない番号と、外れた写真なら空。 */
  Optional<PhotoFormat> findAttachedFormat(String photoId) {
    return jdbc.sql(
            """
            /* catalog.findAttachedFormat */
            SELECT f.format FROM product_photo f JOIN product p ON p.photo = f.photo_id
            WHERE f.photo_id = :photoId AND f.detached_at IS NULL
            """)
        .param("photoId", photoId)
        .query((row, number) -> PhotoFormat.ofCode(row.getString("format")))
        .optional();
  }

  /** 決めた時刻ちょうどまでに外れた写真の番号。 */
  List<String> readDetachedUntil(Instant time) {
    return jdbc.sql(
            """
            /* catalog.readDetachedPhotos */
            SELECT photo_id FROM product_photo
            WHERE detached_at <= :time
            ORDER BY detached_at, photo_id
            """)
        .param("time", SqlTime.toSql(time))
        .query(String.class)
        .list();
  }

  /** 商品に付いている（外れていない）写真の番号。 */
  List<String> readAttached() {
    return jdbc.sql(
            "/* catalog.readAttachedPhotos */ SELECT photo_id FROM product_photo"
                + " WHERE detached_at IS NULL ORDER BY photo_id")
        .query(String.class)
        .list();
  }

  /** 番号のうち、写真の情報があるもの。 */
  List<String> readExisting(Collection<String> photoIds) {
    if (photoIds.isEmpty()) {
      return List.of();
    }
    return jdbc.sql(
            "/* catalog.readExistingPhotos */ SELECT photo_id FROM product_photo"
                + " WHERE photo_id IN (:photoIds)")
        .param("photoIds", photoIds)
        .query(String.class)
        .list();
  }

  /** 外れた写真の情報だけを消す。 */
  void deleteDetached(String photoId) {
    jdbc.sql(
            "/* catalog.deletePhoto */ DELETE FROM product_photo"
                + " WHERE photo_id = :photoId AND detached_at IS NOT NULL")
        .param("photoId", photoId)
        .update();
  }
}
