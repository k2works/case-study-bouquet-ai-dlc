package com.example.bouquet.stock.adapter.persistence;

import com.example.bouquet.stock.domain.model.disposal.Disposal;
import com.example.bouquet.stock.domain.model.expectedarrival.ExpectedArrival;
import com.example.bouquet.stock.domain.model.lot.Lot;
import com.example.bouquet.stock.domain.model.reservation.Reservation;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface ItemStockMapper {

    @Insert("INSERT INTO stk_item_stock (item_id) VALUES (#{itemId}) ON CONFLICT DO NOTHING")
    void insertIfAbsent(@Param("itemId") long itemId);

    @Select("SELECT version FROM stk_item_stock WHERE item_id = #{itemId} FOR UPDATE")
    Long lockVersion(@Param("itemId") long itemId);

    @Select("SELECT version FROM stk_item_stock WHERE item_id = #{itemId}")
    Long selectVersion(@Param("itemId") long itemId);

    @Update("UPDATE stk_item_stock SET version = version + 1 WHERE item_id = #{itemId}")
    void bumpVersion(@Param("itemId") long itemId);

    @Select("SELECT lot_id AS id, arrival_date, expiry_date, quantity FROM stk_lot "
            + "WHERE item_id = #{itemId} ORDER BY lot_id")
    List<Lot> selectLots(@Param("itemId") long itemId);

    @Select("SELECT purchase_order_id, expected_date, quantity, shelf_life_days FROM stk_expected_arrival "
            + "WHERE item_id = #{itemId} ORDER BY expected_date, purchase_order_id")
    List<ExpectedArrival> selectExpectedArrivals(@Param("itemId") long itemId);

    @Select("SELECT order_id, ship_date, quantity FROM stk_reservation "
            + "WHERE item_id = #{itemId} ORDER BY ship_date, order_id")
    List<Reservation> selectReservations(@Param("itemId") long itemId);

    @Select("SELECT disposal_id AS id, lot_id, quantity, reason, note, disposed_date FROM stk_disposal "
            + "WHERE item_id = #{itemId} ORDER BY disposal_id")
    List<Disposal> selectDisposals(@Param("itemId") long itemId);

    @Insert("INSERT INTO stk_lot (item_id, arrival_date, expiry_date, quantity) "
            + "VALUES (#{itemId}, #{arrivalDate}, #{expiryDate}, #{quantity})")
    void insertLot(@Param("itemId") long itemId, @Param("arrivalDate") LocalDate arrivalDate,
                   @Param("expiryDate") LocalDate expiryDate, @Param("quantity") int quantity);

    @Update("UPDATE stk_lot SET quantity = #{quantity} WHERE lot_id = #{lotId}")
    void updateLotQuantity(@Param("lotId") long lotId, @Param("quantity") int quantity);

    @Insert("INSERT INTO stk_expected_arrival (item_id, purchase_order_id, expected_date, quantity, shelf_life_days) "
            + "VALUES (#{itemId}, #{purchaseOrderId}, #{expectedDate}, #{quantity}, #{shelfLifeDays})")
    void insertExpectedArrival(@Param("itemId") long itemId, @Param("purchaseOrderId") long purchaseOrderId,
                               @Param("expectedDate") LocalDate expectedDate, @Param("quantity") int quantity,
                               @Param("shelfLifeDays") int shelfLifeDays);

    @Delete("DELETE FROM stk_expected_arrival WHERE purchase_order_id = #{purchaseOrderId}")
    void deleteExpectedArrival(@Param("purchaseOrderId") long purchaseOrderId);

    @Insert("INSERT INTO stk_reservation (order_id, item_id, ship_date, quantity) "
            + "VALUES (#{orderId}, #{itemId}, #{shipDate}, #{quantity})")
    void insertReservation(@Param("itemId") long itemId, @Param("orderId") long orderId,
                           @Param("shipDate") LocalDate shipDate, @Param("quantity") int quantity);

    @Update("UPDATE stk_reservation SET ship_date = #{shipDate} WHERE order_id = #{orderId} AND item_id = #{itemId}")
    void updateReservationShipDate(@Param("itemId") long itemId, @Param("orderId") long orderId,
                                   @Param("shipDate") LocalDate shipDate);

    @Delete("DELETE FROM stk_reservation WHERE order_id = #{orderId} AND item_id = #{itemId}")
    void deleteReservation(@Param("itemId") long itemId, @Param("orderId") long orderId);

    @Insert("INSERT INTO stk_disposal (item_id, lot_id, quantity, reason, note, disposed_date) "
            + "VALUES (#{itemId}, #{lotId}, #{quantity}, #{reason}, #{note}, #{disposedDate})")
    void insertDisposal(@Param("itemId") long itemId, @Param("lotId") long lotId, @Param("quantity") int quantity,
                        @Param("reason") String reason, @Param("note") String note,
                        @Param("disposedDate") LocalDate disposedDate);
}
