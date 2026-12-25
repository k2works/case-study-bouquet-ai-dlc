package com.example.bouquet.catalog.adapter.persistence;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ItemMapper {

    @Insert("INSERT INTO cat_item (name, shelf_life_days, purchase_unit, lead_time_days, supplier_id) "
            + "VALUES (#{name}, #{shelfLifeDays}, #{purchaseUnit}, #{leadTimeDays}, #{supplierId})")
    @Options(useGeneratedKeys = true, keyProperty = "itemId", keyColumn = "item_id")
    void insert(ItemRow row);

    @Select("SELECT COUNT(*) FROM cat_item WHERE name = #{name}")
    int countByName(String name);

    @Select("SELECT COUNT(*) FROM cat_item WHERE item_id = #{id}")
    int countById(long id);

    @Select("SELECT item_id, name, shelf_life_days, purchase_unit, lead_time_days, supplier_id "
            + "FROM cat_item WHERE item_id = #{id}")
    ItemRow selectById(long id);

    @Select("SELECT item_id, name, shelf_life_days, purchase_unit, lead_time_days, supplier_id "
            + "FROM cat_item ORDER BY item_id")
    List<ItemRow> selectAll();
}
