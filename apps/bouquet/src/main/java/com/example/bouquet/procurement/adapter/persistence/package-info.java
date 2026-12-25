/**
 * 発注の永続化
 *
 * <p>発注と入荷を MyBatis で保存する。入荷の登録の前に、発注の行を FOR UPDATE でロックする。
 */
package com.example.bouquet.procurement.adapter.persistence;
