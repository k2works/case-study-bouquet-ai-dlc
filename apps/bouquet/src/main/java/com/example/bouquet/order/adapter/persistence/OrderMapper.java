package com.example.bouquet.order.adapter.persistence;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface OrderMapper {

    String COLUMNS = "order_id, order_key, customer_id, product_id, product_name, price, destination_name, "
            + "destination_address, destination_phone, delivery_date, ship_date, message, status, change_count, "
            + "ordered_at, version";

    /** 同じ文の結果が、一次キャッシュで使い回されないようにする（毎回、新しい番号を得る）。 */
    @Select("SELECT nextval('ord_order_id_seq')")
    @Options(flushCache = Options.FlushCachePolicy.TRUE, useCache = false)
    long nextId();

    @Insert("INSERT INTO ord_order (order_id, order_key, customer_id, product_id, product_name, price, "
            + "destination_name, destination_address, destination_phone, delivery_date, ship_date, message, status, "
            + "change_count, ordered_at) VALUES (#{orderId}, #{orderKey}, #{customerId}, #{productId}, "
            + "#{productName}, #{price}, #{destinationName}, #{destinationAddress}, #{destinationPhone}, "
            + "#{deliveryDate}, #{shipDate}, #{message}, #{status}, #{changeCount}, #{orderedAt})")
    void insert(OrderRow row);

    @Insert("INSERT INTO ord_order_line (order_id, item_id, quantity) VALUES (#{orderId}, #{itemId}, #{quantity})")
    void insertLine(@Param("orderId") long orderId, @Param("itemId") long itemId, @Param("quantity") int quantity);

    @Select("SELECT " + COLUMNS + " FROM ord_order WHERE order_id = #{id}")
    OrderRow selectById(long id);

    @Select("SELECT " + COLUMNS + " FROM ord_order WHERE order_key = #{orderKey}")
    OrderRow selectByOrderKey(String orderKey);

    @Select("SELECT " + COLUMNS + " FROM ord_order ORDER BY delivery_date, order_id")
    List<OrderRow> selectAll();

    @Select("SELECT COUNT(*) FROM ord_order WHERE ship_date = #{shipDate} AND status = 'SHIPPED'")
    int countShippedOn(@Param("shipDate") LocalDate shipDate);

    /** 条件のあるものだけを AND で絞り込む。出荷日の絞り込みは索引 ix_ord_order_ship (ship_date, status) が効く。 */
    @Select("<script>SELECT " + COLUMNS + " FROM ord_order WHERE 1 = 1"
            + "<if test='shipDateFrom != null'> AND ship_date &gt;= #{shipDateFrom}</if>"
            + "<if test='shipDateTo != null'> AND ship_date &lt;= #{shipDateTo}</if>"
            + "<if test='deliveryDateFrom != null'> AND delivery_date &gt;= #{deliveryDateFrom}</if>"
            + "<if test='deliveryDateTo != null'> AND delivery_date &lt;= #{deliveryDateTo}</if>"
            + "<if test='status != null'> AND status = #{status}</if>"
            + " ORDER BY delivery_date, order_id</script>")
    List<OrderRow> search(@Param("shipDateFrom") LocalDate shipDateFrom, @Param("shipDateTo") LocalDate shipDateTo,
                          @Param("deliveryDateFrom") LocalDate deliveryDateFrom,
                          @Param("deliveryDateTo") LocalDate deliveryDateTo, @Param("status") String status);

    @Select("SELECT " + COLUMNS + " FROM ord_order WHERE customer_id = #{customerId} "
            + "ORDER BY ordered_at DESC, order_id DESC")
    List<OrderRow> selectByCustomerId(long customerId);

    /** 受注済のときだけ出荷済にする。更新した行数を返す（0 なら、すでに出荷済）。 */
    @Update("UPDATE ord_order SET status = 'SHIPPED', version = version + 1 "
            + "WHERE order_id = #{id} AND status = 'ORDERED'")
    int markShipped(long id);

    /** 読んだときの状態（受注済・変更回数・版）のままのときだけ、届け日を変更する。更新した行数を返す（0 なら競り負け）。 */
    @Update("UPDATE ord_order SET delivery_date = #{deliveryDate}, ship_date = #{shipDate}, "
            + "change_count = change_count + 1, version = version + 1 "
            + "WHERE order_id = #{id} AND status = 'ORDERED' AND change_count = #{changeCount} AND version = #{version}")
    int updateDeliveryDate(@Param("id") long id, @Param("deliveryDate") LocalDate deliveryDate,
                           @Param("shipDate") LocalDate shipDate, @Param("changeCount") int changeCount,
                           @Param("version") long version);

    @Select("SELECT " + COLUMNS + " FROM ord_order WHERE status = 'ORDERED' AND ship_date <= #{date} "
            + "ORDER BY ship_date, order_id")
    List<OrderRow> selectOrderedByShipDateUpTo(LocalDate date);

    @Select("SELECT item_id, quantity FROM ord_order_line WHERE order_id = #{orderId} ORDER BY item_id")
    List<OrderLineRow> selectLines(long orderId);
}
