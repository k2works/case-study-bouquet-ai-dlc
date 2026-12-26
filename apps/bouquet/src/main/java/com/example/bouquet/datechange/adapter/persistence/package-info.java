/**
 * 届け日変更の申込の永続化
 *
 * <p>申込を MyBatis で保存する。同じ受注の申込中は 1 件まで（部分一意索引。PostgreSQL。H2 は申込の手順で守る）。
 */
package com.example.bouquet.datechange.adapter.persistence;
