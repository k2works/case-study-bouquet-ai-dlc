package com.example.bouquet.catalog.domain.model.product;

import com.example.bouquet.catalog.domain.model.DomainViolation;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.jmolecules.ddd.annotation.AggregateRoot;

/**
 * 商品
 *
 * <p>集約ルート。構成は 1 行以上で、同じ単品を重複して持たない。登録前は ID を持たない（null）。
 * 構成の単品が登録済みかどうかは、アプリケーションサービスが検査する。
 */
@AggregateRoot
public record Product(ProductId id, ProductName name, Price price, List<CompositionLine> composition) {

    public Product {
        if (composition == null || composition.isEmpty()) {
            throw new DomainViolation("composition", "構成を 1 行以上指定してください");
        }
        Set<Object> seen = new HashSet<>();
        for (CompositionLine line : composition) {
            if (!seen.add(line.itemId())) {
                throw new DomainViolation("composition", "同じ単品が重複しています");
            }
        }
        composition = List.copyOf(composition);
    }

    /**
     * 新しい商品を登録する（ID は採番前）。
     */
    public static Product register(String name, int price, List<CompositionLine> composition) {
        return new Product(null, new ProductName(name), new Price(price), composition);
    }

    /**
     * 採番された ID を持つ商品にする。
     */
    public Product withId(ProductId newId) {
        return new Product(newId, name, price, composition);
    }
}
