package com.example.bouquet.procurement.adapter.persistence;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface PurchaseOrderMapper {

    String COLUMNS = "po.purchase_order_id, po.item_id, po.supplier_id, po.quantity, po.ordered_date, "
            + "po.expected_date, po.status, po.version, a.arrival_id, a.arrival_date, "
            + "a.quantity AS arrival_quantity, a.difference, a.note";
    String FROM = " FROM prc_purchase_order po LEFT JOIN prc_arrival a "
            + "ON a.purchase_order_id = po.purchase_order_id";

    @Insert("INSERT INTO prc_purchase_order (item_id, supplier_id, quantity, ordered_date, expected_date, status) "
            + "VALUES (#{itemId}, #{supplierId}, #{quantity}, #{orderedDate}, #{expectedDate}, #{status})")
    @Options(useGeneratedKeys = true, keyProperty = "purchaseOrderId", keyColumn = "purchase_order_id")
    void insert(PurchaseOrderRow row);

    @Select("SELECT " + COLUMNS + FROM + " WHERE po.purchase_order_id = #{id}")
    PurchaseOrderRow selectById(long id);

    @Select("SELECT purchase_order_id FROM prc_purchase_order WHERE purchase_order_id = #{id} FOR UPDATE")
    Long lock(long id);

    @Select("SELECT " + COLUMNS + FROM + " ORDER BY po.expected_date, po.purchase_order_id")
    List<PurchaseOrderRow> selectAll();

    @Update("UPDATE prc_purchase_order SET status = #{status}, version = version + 1 "
            + "WHERE purchase_order_id = #{id} AND version = #{version}")
    int updateStatus(@Param("id") long id, @Param("status") String status, @Param("version") long version);

    @Insert("INSERT INTO prc_arrival (purchase_order_id, arrival_date, quantity, difference, note) "
            + "VALUES (#{id}, #{arrivalDate}, #{quantity}, #{difference}, #{note})")
    void insertArrival(@Param("id") long id, @Param("arrivalDate") LocalDate arrivalDate,
                       @Param("quantity") int quantity, @Param("difference") int difference,
                       @Param("note") String note);
}
