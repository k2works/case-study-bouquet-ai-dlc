package com.example.bouquet.shipping.adapter.persistence;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ShipmentMapper {

    @Insert("INSERT INTO shp_shipment (order_id, ship_date, shipped_at) VALUES (#{orderId}, #{shipDate}, #{shippedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "shipmentId", keyColumn = "shipment_id")
    void insert(ShipmentRow row);

    @Select("SELECT shipment_id, order_id, ship_date, shipped_at FROM shp_shipment WHERE order_id = #{orderId}")
    ShipmentRow selectByOrderId(long orderId);
}
