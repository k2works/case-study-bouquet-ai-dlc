package com.example.bouquet.ordering.application;

import java.time.LocalDate;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * 受注を探す条件（CT5 の listOrders の input）。個人情報を含まない。
 *
 * @param scope 範囲
 * @param deliveryDate 届け日の絞り込み。空なら「すべて」
 * @param shippingDate 出荷日の絞り込み。空なら「すべて」
 * @param page 示すページ。1 から数える。空なら全件
 */
public record OrderQuery(
    OrderScope scope,
    Optional<LocalDate> deliveryDate,
    Optional<LocalDate> shippingDate,
    OptionalInt page) {}
