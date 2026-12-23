package com.bouquet.inventory.parts;

import java.time.LocalDate;

/** 入荷予定です（契約 C6）。数量は 1 以上です。同じ日に複数の件があるときは、まとめずに別々に返します。 */
public record ArrivalQuantity(LocalDate arrivesOn, int quantity) {}
