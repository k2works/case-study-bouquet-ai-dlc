package com.bouquet.catalog.parts;

import com.bouquet.catalog.BouquetSnapshot;
import java.time.LocalDate;

/**
 * 注文する花束の内容です（契約 C3）。
 *
 * @param materialsArriveOn その日に発注した場合に、花材がすべてそろう日
 */
public record BouquetForOrder(BouquetSnapshot bouquet, LocalDate materialsArriveOn) {}
