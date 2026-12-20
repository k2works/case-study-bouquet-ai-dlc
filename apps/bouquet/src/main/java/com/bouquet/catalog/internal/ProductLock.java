package com.bouquet.catalog.internal;

import com.bouquet.catalog.SaleStatus;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 変える商品の行を、保存のまとまりが終わるまで押さえます（NFR8.16、NFR8.18）。
 *
 * <p>押さえ方は for no key update です。単品を押さえている間も、その単品を使う花束は保存できます。ただし、単品の名前を変える更新だけは、名前に一意の制約があるので、
 * 終わるまで花束の保存を待たせます。
 */
@Repository
class ProductLock {

  private final JdbcClient jdbc;

  ProductLock(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** 今の保存のまとまりだけ、ほかの保存を待つ長さを 2 秒までにします。超えると例外になります（NFR8.23）。 */
  void limitWaiting() {
    jdbc.sql("select set_config('lock_timeout', '2s', true)").query(String.class).single();
  }

  /** 単品の行を押さえ、今の更新の回数を返します。 */
  Optional<Integer> item(long itemId) {
    return jdbc.sql("select revision from catalog.item where item_id = ? for no key update")
        .param(itemId)
        .query(Integer.class)
        .optional();
  }

  /** 花束の行を押さえ、今の更新の回数と販売状態を返します。 */
  Optional<HeldBouquet> bouquet(long bouquetId) {
    return jdbc.sql(
            """
            select revision, sale_status from catalog.bouquet
            where bouquet_id = ? for no key update
            """)
        .param(bouquetId)
        .query((row, rowNumber) ->
            new HeldBouquet(
                row.getInt("revision"), SaleStatus.valueOf(row.getString("sale_status"))))
        .optional();
  }

  /** 押さえた花束の、今の値です。 */
  record HeldBouquet(int revision, SaleStatus saleStatus) {}
}
