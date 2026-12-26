package com.example.bouquet.catalog.application;

import com.example.bouquet.catalog.domain.model.item.ItemId;
import com.example.bouquet.catalog.domain.model.product.CompositionLine;
import com.example.bouquet.catalog.domain.model.product.Product;
import com.example.bouquet.catalog.domain.model.product.ProductRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 商品の更新の整合性（Bolt 5 のレビュー C-1・C-4）。トランザクションの外で動く（コミットされた実データ）ので、
 * 作ったデータは自分で消す。
 *
 * <ul>
 *   <li>構成の置き換え（削除 → 挿入）の途中で失敗したら、更新前の商品が残る（C-1）。</li>
 *   <li>同じ商品を同時に更新しても、構成が混ざらない。どちらかの更新の構成がそのまま残る（C-4）。</li>
 * </ul>
 *
 * <p>実行の違い（H2・実 PostgreSQL）は、サブクラスが接続先で決める。
 */
abstract class CatalogUpdateScenarios {

    @Autowired
    CatalogService catalog;
    @Autowired
    ProductRepository products;
    @Autowired
    PlatformTransactionManager transactions;
    @Autowired
    JdbcTemplate jdbc;

    private long supplierId;
    private final List<Long> itemIds = new ArrayList<>();
    private long productId;

    @BeforeEach
    void setUp() {
        String suffix = Long.toString(System.nanoTime());
        supplierId = catalog.registerSupplier("更新試験の仕入先" + suffix, null).id().value();
        for (int i = 0; i < 4; i++) {
            itemIds.add(catalog.registerItem("更新試験の単品" + i + suffix, 14, 10, 2, supplierId).id().value());
        }
        productId = catalog.registerProduct("更新試験の商品" + suffix, 3000,
                List.of(new CompositionLine(new ItemId(itemIds.get(0)), 5))).id().value();
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM cat_product_composition WHERE product_id = ?", productId);
        jdbc.update("DELETE FROM cat_product WHERE product_id = ?", productId);
        itemIds.forEach(id -> jdbc.update("DELETE FROM cat_item WHERE item_id = ?", id));
        jdbc.update("DELETE FROM cat_supplier WHERE supplier_id = ?", supplierId);
    }

    @Test
    void 構成の置き換えの途中で失敗したら_更新前の商品が残る() {
        Product before = products.findById(new com.example.bouquet.catalog.domain.model.product.ProductId(productId))
                .orElseThrow();
        Product updated = before.update("新しい名前", 9999, List.of(
                new CompositionLine(new ItemId(itemIds.get(1)), 2), new CompositionLine(new ItemId(itemIds.get(2)), 3)));

        // 置き換え（名前・価格の更新、構成の削除と挿入）のあとで失敗させる
        assertThatThrownBy(() -> new TransactionTemplate(transactions).executeWithoutResult(status -> {
            products.update(updated);
            throw new IllegalStateException("置き換えのあとの失敗");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(products.findById(before.id())).contains(before);
    }

    @Test
    void 同じ商品を同時に更新しても_構成は混ざらない() throws Exception {
        Product base = products.findById(new com.example.bouquet.catalog.domain.model.product.ProductId(productId))
                .orElseThrow();
        List<CompositionLine> a = List.of(new CompositionLine(new ItemId(itemIds.get(1)), 2),
                new CompositionLine(new ItemId(itemIds.get(2)), 3));
        List<CompositionLine> b = List.of(new CompositionLine(new ItemId(itemIds.get(2)), 7),
                new CompositionLine(new ItemId(itemIds.get(3)), 4));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 30; round++) {
                CountDownLatch start = new CountDownLatch(1);
                Future<?> fa = pool.submit(() -> update(start, base.update("A", 1000, a)));
                Future<?> fb = pool.submit(() -> update(start, base.update("B", 2000, b)));
                start.countDown();
                fa.get();
                fb.get();

                Product after = products.findById(base.id()).orElseThrow();
                assertThat(after.composition()).as("構成は、A か B のどちらかのまま（round %d）", round)
                        .isIn(a, b);
                assertThat(after.name().value()).isEqualTo(after.composition().equals(a) ? "A" : "B");
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private void update(CountDownLatch start, Product product) {
        try {
            start.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        new TransactionTemplate(transactions).executeWithoutResult(status -> products.update(product));
    }
}
