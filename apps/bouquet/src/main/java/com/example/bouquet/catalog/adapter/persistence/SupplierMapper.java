package com.example.bouquet.catalog.adapter.persistence;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface SupplierMapper {

    @Insert("INSERT INTO cat_supplier (name, contact) VALUES (#{name}, #{contact})")
    @Options(useGeneratedKeys = true, keyProperty = "supplierId", keyColumn = "supplier_id")
    void insert(SupplierRow row);

    @Select("SELECT supplier_id, name, contact FROM cat_supplier WHERE supplier_id = #{id}")
    SupplierRow selectById(long id);

    @Select("SELECT supplier_id, name, contact FROM cat_supplier ORDER BY supplier_id")
    List<SupplierRow> selectAll();
}
