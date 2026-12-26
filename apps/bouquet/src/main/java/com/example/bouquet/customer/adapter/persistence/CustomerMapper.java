package com.example.bouquet.customer.adapter.persistence;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface CustomerMapper {

    @Insert("INSERT INTO cus_customer (account_id, name, contact) VALUES (#{accountId}, #{name}, #{contact})")
    @Options(useGeneratedKeys = true, keyProperty = "customerId", keyColumn = "customer_id")
    void insert(CustomerRow row);

    @Update("UPDATE cus_customer SET name = #{name}, contact = #{contact} WHERE customer_id = #{customerId}")
    int update(CustomerRow row);

    @Select("SELECT customer_id, account_id, name, contact FROM cus_customer WHERE customer_id = #{id}")
    CustomerRow selectById(long id);

    @Select("SELECT customer_id, account_id, name, contact FROM cus_customer WHERE account_id = #{accountId}")
    CustomerRow selectByAccountId(long accountId);

    /**
     * 氏名・連絡先の部分一致。ハイフン（半角・全角）と空白（半角・全角）を除き、小文字にして比べる。
     * ドメインの {@code CustomerSearch.normalize} と同じ整え方（結合テストが突き合わせる）。
     * pattern は、整えた検索語を LIKE のワイルドカードをエスケープして %…% で囲んだもの。null なら条件なし。
     */
    @Select("<script>SELECT customer_id, account_id, name, contact FROM cus_customer "
            + "<if test='pattern != null'>WHERE "
            + "LOWER(REPLACE(REPLACE(REPLACE(REPLACE(name, ' ', ''), '　', ''), '-', ''), '－', '')) LIKE #{pattern} ESCAPE '\\' "
            + "OR LOWER(REPLACE(REPLACE(REPLACE(REPLACE(contact, ' ', ''), '　', ''), '-', ''), '－', '')) LIKE #{pattern} ESCAPE '\\' "
            + "</if>"
            + "ORDER BY name, customer_id LIMIT #{limit}</script>")
    List<CustomerRow> search(@Param("pattern") String pattern, @Param("limit") int limit);

    /** 得意先の行をロックして読む（同じ得意先の届け先の保存を直列にする）。得意先がなければ null。 */
    @Select("SELECT customer_id FROM cus_customer WHERE customer_id = #{customerId} FOR UPDATE")
    Long lockCustomer(long customerId);

    /**
     * 同じ内容がなければ保存する。H2 と PostgreSQL の両方で通る書き方（ON CONFLICT は H2 にない）。
     * SELECT の値は、PostgreSQL が型を決められるよう CAST する。同時の保存は、呼び出し側が得意先の行ロックで直列にする。
     */
    @Insert("INSERT INTO cus_destination (customer_id, name, address, phone, last_used_at) "
            + "SELECT CAST(#{customerId} AS BIGINT), CAST(#{name} AS VARCHAR(100)), "
            + "CAST(#{address} AS VARCHAR(300)), CAST(#{phone} AS VARCHAR(30)), CAST(#{lastUsedAt} AS TIMESTAMP) "
            + "WHERE NOT EXISTS (SELECT 1 FROM cus_destination WHERE customer_id = #{customerId} "
            + "AND name = #{name} AND address = #{address} AND phone = #{phone})")
    void insertDestinationIfAbsent(DestinationRow row);

    /** 使い直した届け先の使った日時を新しくする（新しく入れた行は同じ値なので変わらない）。一覧の並びは最近使った順。 */
    @Update("UPDATE cus_destination SET last_used_at = #{lastUsedAt} WHERE customer_id = #{customerId} "
            + "AND name = #{name} AND address = #{address} AND phone = #{phone} AND last_used_at < #{lastUsedAt}")
    void touchDestination(DestinationRow row);

    @Select("SELECT destination_id, customer_id, name, address, phone FROM cus_destination "
            + "WHERE customer_id = #{customerId} ORDER BY last_used_at DESC, destination_id DESC")
    List<DestinationRow> selectDestinations(long customerId);

    @Select("SELECT destination_id, customer_id, name, address, phone FROM cus_destination "
            + "WHERE customer_id = #{customerId} AND destination_id = #{destinationId}")
    DestinationRow selectDestination(@Param("customerId") long customerId, @Param("destinationId") long destinationId);

    @Delete("DELETE FROM cus_destination WHERE customer_id = #{customerId} AND destination_id = #{destinationId}")
    int deleteDestination(@Param("customerId") long customerId, @Param("destinationId") long destinationId);
}
