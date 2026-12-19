package com.example.bouquet.productcatalog.domain;

/**
 * 花材。花束の材料になる花や葉。
 *
 * @param materialId 花材の番号。意味を持たない文字
 * @param name 花材名
 * @param shelfLifeDays 品質維持日数
 * @param version 版の番号
 */
public record Material(String materialId, String name, int shelfLifeDays, int version) {}
