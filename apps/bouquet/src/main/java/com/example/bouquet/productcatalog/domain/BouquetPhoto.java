package com.example.bouquet.productcatalog.domain;

/**
 * 花束の写真の、中身を除いた内容。一覧では中身を読まない（PD13）。
 *
 * @param format 形式
 * @param byteSize バイト数
 * @param width 幅
 * @param height 高さ
 * @param description 写真の説明
 */
public record BouquetPhoto(
    PhotoFormat format, int byteSize, int width, int height, String description) {}
