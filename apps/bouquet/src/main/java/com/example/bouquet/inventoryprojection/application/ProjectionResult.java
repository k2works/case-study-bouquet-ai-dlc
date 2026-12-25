package com.example.bouquet.inventoryprojection.application;

import java.util.List;

/**
 * 在庫推移の答え（CT8）。
 *
 * @param materials 花材ごとの在庫推移。不足、廃棄、そのほかの順で、同じまとまりの中は登録した順
 * @param unenteredWithDemand 在庫が未入力で、期間の中に出庫予定がある花材の数。絞り込んでいてもいなくても同じ値
 * @param anyMaterial 花材が 1 つでも登録されているか。絞り込んでいてもいなくても同じ値（W16 の 6）
 */
public record ProjectionResult(
    List<MaterialProjection> materials, int unenteredWithDemand, boolean anyMaterial) {}
