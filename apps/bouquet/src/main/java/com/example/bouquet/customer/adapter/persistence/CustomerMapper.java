package com.example.bouquet.customer.adapter.persistence;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface CustomerMapper {

    @Insert("INSERT INTO cus_customer (account_id, name, contact) VALUES (#{accountId}, #{name}, #{contact})")
    @Options(useGeneratedKeys = true, keyProperty = "customerId", keyColumn = "customer_id")
    void insert(CustomerRow row);

    @Select("SELECT customer_id, account_id, name, contact FROM cus_customer WHERE customer_id = #{id}")
    CustomerRow selectById(long id);

    @Select("SELECT customer_id, account_id, name, contact FROM cus_customer WHERE account_id = #{accountId}")
    CustomerRow selectByAccountId(long accountId);
}
