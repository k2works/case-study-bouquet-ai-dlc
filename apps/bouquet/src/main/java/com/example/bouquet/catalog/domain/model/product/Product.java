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
     * 名前・価格・構成を更新した商品を返す（ID は変わらない。検査は登録と同じ）。
     *
     * <p>登録済みの受注は、受注時に複写した構成を持つので、この更新の影響を受けない。
     */
    public Product update(String newName, int newPrice, List<CompositionLine> newComposition) {
        return new Product(id, new ProductName(newName), new Price(newPrice), newComposition);
    }

    /**
     * 採番された ID を持つ商品にする。
     */
    public Product withId(ProductId newId) {
        return new Product(newId, name, price, composition);
    }
}
