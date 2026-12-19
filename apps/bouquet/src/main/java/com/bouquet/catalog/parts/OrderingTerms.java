package com.bouquet.catalog.parts;

import java.time.LocalDate;

/**
 * 単品の発注の条件です（契約 C3）。
 *
 * @param arrivesOn その日に発注した場合の入荷日
 */
public record OrderingTerms(
    String itemName, int purchaseUnit, int leadTimeDays, LocalDate arrivesOn) {}
