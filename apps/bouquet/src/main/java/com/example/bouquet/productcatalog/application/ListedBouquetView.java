package com.example.bouquet.productcatalog.application;

/**
 * 得意先に見せる「出す」の花束（CT2）。構成は渡さない。
 *
 * @param bouquetId 花束の番号
 * @param name 花束名
 * @param price 税込みの価格（円）
 */
public record ListedBouquetView(String bouquetId, String name, int price) {}
