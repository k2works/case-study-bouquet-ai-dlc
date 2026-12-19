package com.example.bouquet.staffaccess.domain;

import java.time.OffsetDateTime;

/**
 * ログイン中の状態。
 *
 * @param sessionHash ログイン中の印を変換した値。印そのものは保存しない
 * @param loginName ログインしているスタッフ
 * @param lastOperatedAt 最後に操作した日時
 */
public record StaffSession(String sessionHash, String loginName, OffsetDateTime lastOperatedAt) {}
