package com.example.bouquet.datechange.adapter.persistence;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface DateChangeRequestMapper {

    String COLUMNS = "request_id, order_id, requested_delivery_date, status, requested_at, decided_at";

    /** 申込中として保存する。open_order_id（申込中の受注 ID）の UNIQUE が、申込中の重複を拒む。 */
    @Insert("INSERT INTO dch_date_change_request (order_id, requested_delivery_date, status, requested_at, "
            + "open_order_id) VALUES (#{orderId}, #{requestedDeliveryDate}, #{status}, #{requestedAt}, #{orderId})")
    @Options(useGeneratedKeys = true, keyProperty = "requestId", keyColumn = "request_id")
    void insert(DateChangeRequestRow row);

    @Select("SELECT " + COLUMNS + " FROM dch_date_change_request WHERE request_id = #{id}")
    DateChangeRequestRow selectById(long id);

    @Select("SELECT " + COLUMNS + " FROM dch_date_change_request WHERE request_id = #{id} FOR UPDATE")
    DateChangeRequestRow selectByIdForUpdate(long id);

    @Select("SELECT " + COLUMNS + " FROM dch_date_change_request WHERE order_id = #{orderId} "
            + "AND status = 'REQUESTED'")
    DateChangeRequestRow selectOpenByOrderId(long orderId);

    @Select("SELECT " + COLUMNS + " FROM dch_date_change_request WHERE order_id = #{orderId} "
            + "ORDER BY requested_at DESC, request_id DESC LIMIT 1")
    DateChangeRequestRow selectLatestByOrderId(long orderId);

    @Select("SELECT " + COLUMNS + " FROM dch_date_change_request WHERE status = 'REQUESTED' "
            + "ORDER BY requested_at, request_id")
    List<DateChangeRequestRow> selectOpen();

    /** 申込中のときだけ、判断を保存する。申込中ではなくなるので open_order_id を NULL にする。更新した行数を返す。 */
    @Update("UPDATE dch_date_change_request SET status = #{status}, decided_at = #{decidedAt}, "
            + "open_order_id = NULL WHERE request_id = #{id} AND status = 'REQUESTED'")
    int decide(@Param("id") long id, @Param("status") String status, @Param("decidedAt") LocalDateTime decidedAt);
}
