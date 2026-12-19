package com.bouquet.accounts.internal;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/**
 * 会員登録をした得意先です。
 *
 * @param customerId 保存する前は null
 * @param email 前後の空白を除き、小文字にそろえた値
 * @param passwordHash 元のパスワードに戻せない値
 */
@Table(schema = "accounts", name = "customer")
record Customer(
    @Id Long customerId, String name, String email, String phone, String passwordHash) {}
