package com.example.bouquet.ordering.domain;

import java.time.LocalDate;

/**
 * 取り消せなかった理由を決めるために読み直す、受注の状態と出荷日だけ（LC27、PD38）。個人情報を含まない。
 *
 * @param status 保存した受注の状態
 * @param shippingDate 出荷日
 */
public record OrderState(String status, LocalDate shippingDate) {}
