package com.example.bouquet.customer.domain.model.customer;

import org.jmolecules.ddd.annotation.ValueObject;

/** 得意先が保存している届け先。保存した届け先の ID（削除・選択の指定に使う）と、届け先の内容。 */
@ValueObject
public record SavedDestination(long id, Destination destination) {
}
