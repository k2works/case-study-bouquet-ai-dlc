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
        public Item update(Item item) {
            all.replaceAll(i -> i.id().equals(item.id()) ? item : i);
            return item;
        }

        @Override
        public boolean existsByNameExcluding(String name, ItemId self) {
            return all.stream().anyMatch(i -> i.name().value().equals(name) && !i.id().equals(self));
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

        @Override
        public java.util.Optional<Product> findById(com.example.bouquet.catalog.domain.model.product.ProductId id) {
            return all.stream().filter(p -> p.id().equals(id)).findFirst();
        }

        @Override
        public Product update(Product product) {
            all.replaceAll(p -> p.id().equals(product.id()) ? product : p);
            return product;
        }
    }

    // ---- 更新（US-02・US-04） ----

    @Test
    void 単品を更新すると属性が保存される() {
        long supplier = service.registerSupplier("花市場", null).id().value();
        long other = service.registerSupplier("南房総", null).id().value();
        long rose = service.registerItem("バラ", 7, 10, 2, supplier).id().value();

        Item updated = service.updateItem(rose, "赤バラ", 5, 20, 3, other);

        assertThat(updated.id().value()).isEqualTo(rose);
        assertThat(service.findItemInfo(rose).orElseThrow())
                .isEqualTo(new CatalogService.ItemInfo(rose, "赤バラ", 5, 20, 3, other));
    }

    @Test
    void 単品の名前を変えずに更新できる_自分自身は重複としない() {
        long supplier = service.registerSupplier("花市場", null).id().value();
        long rose = service.registerItem("バラ", 7, 10, 2, supplier).id().value();

        service.updateItem(rose, "バラ", 9, 10, 2, supplier);

        assertThat(service.findItemInfo(rose).orElseThrow().shelfLifeDays()).isEqualTo(9);
    }

    @Test
    void 別の単品と同じ名前には更新できず_更新前の属性が残る() {
        long supplier = service.registerSupplier("花市場", null).id().value();
        long rose = service.registerItem("バラ", 7, 10, 2, supplier).id().value();
        service.registerItem("カスミソウ", 5, 10, 2, supplier);

        assertThatThrownBy(() -> service.updateItem(rose, " カスミソウ ", 9, 10, 2, supplier))
                .isInstanceOfSatisfying(DomainViolation.class, e -> assertThat(e.field()).isEqualTo("name"));

        assertThat(service.findItemInfo(rose).orElseThrow().name()).isEqualTo("バラ");
        assertThat(service.findItemInfo(rose).orElseThrow().shelfLifeDays()).isEqualTo(7);
    }

    @Test
    void 登録されていない仕入先には更新できない() {
        long supplier = service.registerSupplier("花市場", null).id().value();
        long rose = service.registerItem("バラ", 7, 10, 2, supplier).id().value();

        assertThatThrownBy(() -> service.updateItem(rose, "バラ", 7, 10, 2, 999L))
                .isInstanceOfSatisfying(DomainViolation.class, e -> assertThat(e.field()).isEqualTo("supplierId"));
        assertThatThrownBy(() -> service.updateItem(rose, "バラ", 7, 10, 2, null))
                .isInstanceOfSatisfying(DomainViolation.class, e -> assertThat(e.field()).isEqualTo("supplierId"));
        assertThat(service.findItemInfo(rose).orElseThrow().supplierId()).isEqualTo(supplier);
    }

    @Test
    void 登録されていない単品は更新できない() {
        long supplier = service.registerSupplier("花市場", null).id().value();

        assertThatThrownBy(() -> service.updateItem(999L, "バラ", 7, 10, 2, supplier))
                .isInstanceOfSatisfying(DomainViolation.class, e -> assertThat(e.field()).isEqualTo("itemId"));
    }

    @Test
    void 商品を更新すると名前と価格と構成が保存される() {
        long supplier = service.registerSupplier("花市場", null).id().value();
        long rose = service.registerItem("バラ", 7, 10, 2, supplier).id().value();
        long baby = service.registerItem("カスミソウ", 5, 10, 2, supplier).id().value();
        long productId = service.registerProduct("バラの花束", 3000,
                List.of(new CompositionLine(new ItemId(rose), 5))).id().value();

        service.updateProduct(productId, "豪華なバラの花束", 4000,
                List.of(new CompositionLine(new ItemId(rose), 8), new CompositionLine(new ItemId(baby), 2)));

        assertThat(service.findProductInfo(productId).orElseThrow())
                .isEqualTo(new CatalogService.ProductInfo(productId, "豪華なバラの花束", 4000,
                        List.of(new CatalogService.ProductLine(rose, 8), new CatalogService.ProductLine(baby, 2))));
    }

    @Test
    void 登録されていない単品を含む構成には更新できず_更新前の構成が残る() {
        long supplier = service.registerSupplier("花市場", null).id().value();
        long rose = service.registerItem("バラ", 7, 10, 2, supplier).id().value();
        long productId = service.registerProduct("バラの花束", 3000,
                List.of(new CompositionLine(new ItemId(rose), 5))).id().value();

        assertThatThrownBy(() -> service.updateProduct(productId, "新名称", 1,
                List.of(new CompositionLine(new ItemId(999L), 1))))
                .isInstanceOfSatisfying(DomainViolation.class, e -> assertThat(e.field()).isEqualTo("composition"));

        CatalogService.ProductInfo info = service.findProductInfo(productId).orElseThrow();
        assertThat(info.name()).isEqualTo("バラの花束");
        assertThat(info.lines()).containsExactly(new CatalogService.ProductLine(rose, 5));
    }

    @Test
    void 登録されていない商品は更新できない() {
        assertThatThrownBy(() -> service.updateProduct(999L, "花束", 100,
                List.of(new CompositionLine(new ItemId(1L), 1))))
                .isInstanceOfSatisfying(DomainViolation.class, e -> assertThat(e.field()).isEqualTo("productId"));
    }
}
