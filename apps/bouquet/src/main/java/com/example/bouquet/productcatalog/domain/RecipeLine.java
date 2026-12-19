package com.example.bouquet.productcatalog.domain;

/**
 * 構成の行。花束 1 つに使う花材と、その本数。
 *
 * @param materialId 花材の番号
 * @param quantity 本数
 */
public record RecipeLine(String materialId, int quantity) {}
