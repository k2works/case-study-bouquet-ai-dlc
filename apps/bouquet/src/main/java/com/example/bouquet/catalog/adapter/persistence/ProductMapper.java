package com.example.bouquet.catalog.adapter.persistence;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface ProductMapper {

    @Insert("INSERT INTO cat_product (name, price) VALUES (#{name}, #{price})")
    @Options(useGeneratedKeys = true, keyProperty = "productId", keyColumn = "product_id")
    void insert(ProductRow row);

    @Insert("INSERT INTO cat_product_composition (product_id, item_id, quantity) "
            + "VALUES (#{productId}, #{itemId}, #{quantity})")
    void insertComposition(CompositionRow row);

    /** 商品の行をロックして読む（構成の置き換えを直列にする）。商品がなければ null。 */
    @Select("SELECT product_id FROM cat_product WHERE product_id = #{productId} FOR UPDATE")
    Long lockProduct(long productId);

    @Update("UPDATE cat_product SET name = #{name}, price = #{price} WHERE product_id = #{productId}")
    int update(ProductRow row);

    @Delete("DELETE FROM cat_product_composition WHERE product_id = #{productId}")
    void deleteCompositions(long productId);

    @Select("SELECT product_id, name, price FROM cat_product WHERE product_id = #{productId}")
    ProductRow selectById(long productId);

    @Select("SELECT product_id, item_id, quantity FROM cat_product_composition WHERE product_id = #{productId} "
            + "ORDER BY item_id")
    List<CompositionRow> selectCompositions(long productId);

    @Select("SELECT product_id, name, price FROM cat_product ORDER BY product_id")
    List<ProductRow> selectAll();

    @Select("SELECT product_id, item_id, quantity FROM cat_product_composition "
            + "ORDER BY product_id, item_id")
    List<CompositionRow> selectAllCompositions();
}
