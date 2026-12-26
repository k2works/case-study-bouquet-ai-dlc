package com.bouquet.catalog.parts;

import java.time.LocalDate;

/** 入荷した日と、その花材を使える最後の日です（契約 C3）。 */
public record UsablePeriod(LocalDate arrivedOn, LocalDate usableUntil) {}
