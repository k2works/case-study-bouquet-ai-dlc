package com.example.bouquet.catalog.adapter.persistence;

import com.example.bouquet.catalog.domain.model.item.ItemId;
import com.example.bouquet.catalog.domain.model.product.CompositionLine;
import com.example.bouquet.catalog.domain.model.product.Price;
import com.example.bouquet.catalog.domain.model.product.Product;
import com.example.bouquet.catalog.domain.model.product.ProductId;
import com.example.bouquet.catalog.domain.model.product.ProductName;
import com.example.bouquet.catalog.domain.model.product.ProductRepository;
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
