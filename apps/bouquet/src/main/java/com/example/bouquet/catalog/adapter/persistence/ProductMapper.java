package com.example.bouquet.catalog.adapter.persistence;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ProductMapper {

    @Insert("INSERT INTO cat_product (name, price) VALUES (#{name}, #{price})")
    @Options(useGeneratedKeys = true, keyProperty = "productId", keyColumn = "product_id")
    void insert(ProductRow row);

    @Insert("INSERT INTO cat_product_composition (product_id, item_id, quantity) "
            + "VALUES (#{productId}, #{itemId}, #{quantity})")
    void insertComposition(CompositionRow row);

    @Select("SELECT product_id, name, price FROM cat_product ORDER BY product_id")
    List<ProductRow> selectAll();

    @Select("SELECT product_id, item_id, quantity FROM cat_product_composition "
            + "ORDER BY product_id, item_id")
    List<CompositionRow> selectAllCompositions();
}
