/**
 * 在庫の永続化
 *
 * <p>単品の在庫計画を MyBatis で保存する。確保の判定の前に、単品の行を FOR UPDATE でロックする。
 */
package com.example.bouquet.stock.adapter.persistence;
