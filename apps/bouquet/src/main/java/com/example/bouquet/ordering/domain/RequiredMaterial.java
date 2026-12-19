package com.example.bouquet.ordering.domain;

/**
 * 必要な花材。注文時の構成の写し。
 *
 * @param materialId 花材の番号
 * @param quantity 本数
 */
public record RequiredMaterial(String materialId, int quantity) {}
