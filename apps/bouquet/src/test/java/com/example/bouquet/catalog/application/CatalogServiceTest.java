package com.example.bouquet.catalog.application;

import com.example.bouquet.catalog.domain.model.DomainViolation;
import com.example.bouquet.catalog.domain.model.item.Item;
import com.example.bouquet.catalog.domain.model.item.ItemId;
import com.example.bouquet.catalog.domain.model.item.ItemRepository;
import com.example.bouquet.catalog.domain.model.product.CompositionLine;
import com.example.bouquet.catalog.domain.model.product.Product;
import com.example.bouquet.catalog.domain.model.product.ProductRepository;
import com.example.bouquet.catalog.domain.model.supplier.Supplier;
import com.example.bouquet.catalog.domain.model.supplier.SupplierId;
import com.example.bouquet.catalog.domain.model.supplier.SupplierRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CatalogServiceTest {

    private final InMemorySuppliers suppliers = new InMemorySuppliers();
    private final InMemoryItems items = new InMemoryItems();
    private final InMemoryProducts products = new InMemoryProducts();
    private CatalogService service;

    @BeforeEach
    void setUp() {
        service = new CatalogService(suppliers, items, products);
    }

    @Test
    void 仕入先を登録するとIDが採番される() {
        Supplier supplier = service.registerSupplier("花市場", null);

        assertThat(supplier.id()).isNotNull();
        assertThat(suppliers.all).hasSize(1);
    }

    @Test
    void 単品を登録するとIDが採番され保存される() {
        SupplierId supplierId = service.registerSupplier("花市場", null).id();

        Item item = service.registerItem("バラ", 7, 10, 2, supplierId.value());

        assertThat(item.id()).isNotNull();
        assertThat(items.all).hasSize(1);
    }

    @Test
    void 登録されていない仕入先の単品は登録できない() {
        assertThatThrownBy(() -> service.registerItem("バラ", 7, 10, 2, 999L))
                .isInstanceOfSatisfying(DomainViolation.class,
                        e -> assertThat(e.field()).isEqualTo("supplierId"));
        assertThat(items.all).isEmpty();
    }

    @Test
    void 仕入先が未指定の単品は登録できない() {
        assertThatThrownBy(() -> service.registerItem("バラ", 7, 10, 2, null))
                .isInstanceOfSatisfying(DomainViolation.class,
                        e -> assertThat(e.field()).isEqualTo("supplierId"));
    }

    @Test
    void 同じ名前の単品は登録できない() {
        long supplierId = service.registerSupplier("花市場", null).id().value();
        service.registerItem("バラ", 7, 10, 2, supplierId);

        assertThatThrownBy(() -> service.registerItem("バラ", 5, 5, 1, supplierId))
                .isInstanceOfSatisfying(DomainViolation.class,
                        e -> assertThat(e.field()).isEqualTo("name"));
        assertThat(items.all).hasSize(1);
    }

    @Test
    void 前後の空白を除いて同じ名前は重複とみなす() {
        long supplierId = service.registerSupplier("花市場", null).id().value();
        service.registerItem("バラ", 7, 10, 2, supplierId);

        assertThatThrownBy(() -> service.registerItem(" バラ ", 5, 5, 1, supplierId))
                .isInstanceOf(DomainViolation.class);
    }

    @Test
    void 登録済みの単品で商品を登録できる() {
        long supplierId = service.registerSupplier("花市場", null).id().value();
        long rose = service.registerItem("バラ", 7, 10, 2, supplierId).id().value();

        Product product = service.registerProduct("バラの花束", 3000, List.of(new CompositionLine(new ItemId(rose), 5)));

        assertThat(product.id()).isNotNull();
        assertThat(products.all).hasSize(1);
    }

    @Test
    void 登録されていない単品を指す構成の商品は登録できない() {
        assertThatThrownBy(() -> service.registerProduct("謎の花束", 1000,
                List.of(new CompositionLine(new ItemId(999L), 1))))
                .isInstanceOfSatisfying(DomainViolation.class,
                        e -> assertThat(e.field()).isEqualTo("composition"));
        assertThat(products.all).isEmpty();
    }

    @Test
    void 商品の不変条件の違反は保存前に拒否される() {
        assertThatThrownBy(() -> service.registerProduct("空の花束", 1000, List.of()))
                .isInstanceOf(DomainViolation.class);
        assertThat(products.all).isEmpty();
    }

    @Test
    void 商品の一覧は登録した順に返る() {
        long supplierId = service.registerSupplier("花市場", null).id().value();
        ItemId rose = service.registerItem("バラ", 7, 10, 2, supplierId).id();
        service.registerProduct("A", 1000, List.of(new CompositionLine(rose, 1)));
        service.registerProduct("B", 2000, List.of(new CompositionLine(rose, 2)));

        assertThat(service.listProducts()).extracting(p -> p.name().value()).containsExactly("A", "B");
    }

    // ---- ポートのスタブ（メモリ上） ----

    static class InMemorySuppliers implements SupplierRepository {
        final List<Supplier> all = new ArrayList<>();

        @Override
        public Supplier save(Supplier supplier) {
            Supplier saved = supplier.withId(new SupplierId(all.size() + 1L));
            all.add(saved);
            return saved;
        }

        @Override
        public Optional<Supplier> findById(SupplierId id) {
            return all.stream().filter(s -> s.id().equals(id)).findFirst();
        }

        @Override
        public List<Supplier> findAll() {
            return List.copyOf(all);
        }
    }

    static class InMemoryItems implements ItemRepository {
        final List<Item> all = new ArrayList<>();

        @Override
        public Item save(Item item) {
            Item saved = item.withId(new ItemId(all.size() + 1L));
            all.add(saved);
            return saved;
        }

        @Override
        public boolean existsByName(String name) {
            return all.stream().anyMatch(i -> i.name().value().equals(name));
        }

        @Override
        public boolean existsById(ItemId id) {
            return all.stream().anyMatch(i -> i.id().equals(id));
        }

        @Override
        public java.util.Optional<Item> findById(ItemId id) {
            return all.stream().filter(i -> i.id().equals(id)).findFirst();
        }

        @Override
        public List<Item> findAll() {
            return List.copyOf(all);
        }
    }

    @Test
    void 商品の属性と構成を_ドメインの型を渡さず読める() {
        long supplierId = service.registerSupplier("花市場", null).id().value();
        long rose = service.registerItem("バラ", 7, 10, 2, supplierId).id().value();
        long baby = service.registerItem("カスミソウ", 5, 10, 2, supplierId).id().value();
        long productId = service.registerProduct("バラの花束", 5000,
                List.of(new CompositionLine(new ItemId(rose), 3), new CompositionLine(new ItemId(baby), 2)))
                .id().value();

        CatalogService.ProductInfo info = service.findProductInfo(productId).orElseThrow();

        assertThat(info.productId()).isEqualTo(productId);
        assertThat(info.name()).isEqualTo("バラの花束");
        assertThat(info.price()).isEqualTo(5000);
        assertThat(info.lines()).containsExactlyInAnyOrder(new CatalogService.ProductLine(rose, 3),
                new CatalogService.ProductLine(baby, 2));
        assertThat(service.listProductInfos()).extracting(CatalogService.ProductInfo::productId)
                .containsExactly(productId);
    }

    @Test
    void 登録されていない商品は空() {
        assertThat(service.findProductInfo(999L)).isEmpty();
    }

    static class InMemoryProducts implements ProductRepository {
        final List<Product> all = new ArrayList<>();

        @Override
        public Product save(Product product) {
            Product saved = product.withId(new com.example.bouquet.catalog.domain.model.product.ProductId(all.size() + 1L));
            all.add(saved);
            return saved;
        }

        @Override
        public List<Product> findAll() {
            return List.copyOf(all);
        }
    }
}
