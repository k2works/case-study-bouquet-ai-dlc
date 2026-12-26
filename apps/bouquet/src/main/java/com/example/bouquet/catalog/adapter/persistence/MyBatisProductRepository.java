package com.example.bouquet.catalog.adapter.persistence;

import com.example.bouquet.catalog.domain.model.item.ItemId;
import com.example.bouquet.catalog.domain.model.product.CompositionLine;
import com.example.bouquet.catalog.domain.model.product.Price;
import com.example.bouquet.catalog.domain.model.product.Product;
import com.example.bouquet.catalog.domain.model.product.ProductId;
import com.example.bouquet.catalog.domain.model.product.ProductName;
import com.example.bouquet.catalog.domain.model.product.ProductRepository;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jmolecules.architecture.hexagonal.SecondaryAdapter;

/**
 * 商品リポジトリの MyBatis 実装
 */
@Repository
@SecondaryAdapter
public class MyBatisProductRepository implements ProductRepository {

    private final ProductMapper mapper;

    public MyBatisProductRepository(ProductMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Product save(Product product) {
        ProductRow row = new ProductRow();
        row.setName(product.name().value());
        row.setPrice(product.price().value());
        mapper.insert(row);
        for (CompositionLine line : product.composition()) {
            CompositionRow c = new CompositionRow();
            c.setProductId(row.getProductId());
            c.setItemId(line.itemId().value());
            c.setQuantity(line.quantity());
            mapper.insertComposition(c);
        }
        return product.withId(new ProductId(row.getProductId()));
    }

    @Override
    public java.util.Optional<Product> findById(ProductId id) {
        ProductRow row = mapper.selectById(id.value());
        if (row == null) {
            return java.util.Optional.empty();
        }
        List<CompositionLine> lines = mapper.selectCompositions(id.value()).stream()
                .map(r -> new CompositionLine(new ItemId(r.getItemId()), r.getQuantity())).toList();
        return java.util.Optional.of(new Product(new ProductId(row.getProductId()), new ProductName(row.getName()),
                new Price(row.getPrice()), lines));
    }

    /**
     * 名前・価格の更新と、構成の置き換え（削除して挿入）。呼び出し元のトランザクションの中で全部成功するか全部失敗する。
     *
     * <p>最初に商品の行をロックして、同じ商品の更新を直列にする。ロックなしでは、2 つの更新の「削除」と「挿入」が
     * 入り混じり、両方の構成が混ざって残りうる（Bolt 5 のレビュー C-4）。
     */
    @Override
    public Product update(Product product) {
        if (mapper.lockProduct(product.id().value()) == null) {
            throw new EmptyResultDataAccessException("更新する商品が見つかりません: " + product.id().value(), 1);
        }
        ProductRow row = new ProductRow();
        row.setProductId(product.id().value());
        row.setName(product.name().value());
        row.setPrice(product.price().value());
        mapper.update(row);
        mapper.deleteCompositions(product.id().value());
        for (CompositionLine line : product.composition()) {
            CompositionRow c = new CompositionRow();
            c.setProductId(product.id().value());
            c.setItemId(line.itemId().value());
            c.setQuantity(line.quantity());
            mapper.insertComposition(c);
        }
        return product;
    }

    @Override
    public List<Product> findAll() {
        Map<Long, List<CompositionLine>> lines = mapper.selectAllCompositions().stream()
                .collect(Collectors.groupingBy(CompositionRow::getProductId, java.util.LinkedHashMap::new,
                        Collectors.mapping(r -> new CompositionLine(new ItemId(r.getItemId()), r.getQuantity()),
                                Collectors.toCollection(ArrayList::new))));
        return mapper.selectAll().stream()
                .map(r -> new Product(new ProductId(r.getProductId()), new ProductName(r.getName()),
                        new Price(r.getPrice()), lines.getOrDefault(r.getProductId(), List.of())))
                .toList();
    }
}
