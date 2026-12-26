package com.example.bouquet.catalog.adapter.persistence;

import com.example.bouquet.catalog.domain.model.item.Item;
import com.example.bouquet.catalog.domain.model.item.ItemId;
import com.example.bouquet.catalog.domain.model.item.ItemRepository;
import com.example.bouquet.catalog.domain.model.product.CompositionLine;
import com.example.bouquet.catalog.domain.model.product.Product;
import com.example.bouquet.catalog.domain.model.product.ProductRepository;
import com.example.bouquet.catalog.domain.model.supplier.Supplier;
import com.example.bouquet.catalog.domain.model.supplier.SupplierId;
import com.example.bouquet.catalog.domain.model.supplier.SupplierRepository;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 結合テスト（H2。PostgreSQL 互換モード）。マイグレーション（V1）が適用された DB に対して実行する。
 */
@MybatisTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({MyBatisSupplierRepository.class, MyBatisItemRepository.class, MyBatisProductRepository.class})
class CatalogRepositoryTest {

    @Autowired
    SupplierRepository suppliers;
    @Autowired
    ItemRepository items;
    @Autowired
    ProductRepository products;

    private SupplierId newSupplier() {
        return suppliers.save(Supplier.register("花市場", "03-0000-0000")).id();
    }

    @Test
    void 仕入先を保存するとIDが採番され検索できる() {
        Supplier saved = suppliers.save(Supplier.register("花市場", null));

        assertThat(saved.id()).isNotNull();
        assertThat(suppliers.findById(saved.id())).contains(saved);
        assertThat(suppliers.findAll()).contains(saved);
    }

    @Test
    void 存在しない仕入先は空で返る() {
        assertThat(suppliers.findById(new SupplierId(9999L))).isEmpty();
    }

    @Test
    void 単品を保存すると全属性が復元できる() {
        SupplierId supplierId = newSupplier();

        Item saved = items.save(Item.register("バラ", 7, 10, 2, supplierId));

        assertThat(saved.id()).isNotNull();
        assertThat(items.findAll()).containsExactly(saved);
        assertThat(items.existsById(saved.id())).isTrue();
        assertThat(items.existsById(new ItemId(9999L))).isFalse();
    }

    @Test
    void 単品名の存在を調べられる() {
        items.save(Item.register("バラ", 7, 10, 2, newSupplier()));

        assertThat(items.existsByName("バラ")).isTrue();
        assertThat(items.existsByName("カスミ草")).isFalse();
    }

    @Test
    void 単品名の一意制約に違反すると例外になる() {
        SupplierId supplierId = newSupplier();
        items.save(Item.register("バラ", 7, 10, 2, supplierId));

        assertThatThrownBy(() -> items.save(Item.register("バラ", 5, 5, 1, supplierId)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 存在しない仕入先を指す単品は外部キー違反になる() {
        assertThatThrownBy(() -> items.save(Item.register("バラ", 7, 10, 2, new SupplierId(9999L))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 商品を保存すると構成も復元できる() {
        SupplierId supplierId = newSupplier();
        ItemId rose = items.save(Item.register("バラ", 7, 10, 2, supplierId)).id();
        ItemId babysBreath = items.save(Item.register("カスミ草", 5, 10, 2, supplierId)).id();

        Product saved = products.save(Product.register("バラの花束", 3000,
                List.of(new CompositionLine(rose, 5), new CompositionLine(babysBreath, 2))));

        assertThat(saved.id()).isNotNull();
        List<Product> found = products.findAll();
        assertThat(found).hasSize(1);
        assertThat(found.get(0).name().value()).isEqualTo("バラの花束");
        assertThat(found.get(0).price().value()).isEqualTo(3000);
        assertThat(found.get(0).composition())
                .containsExactlyInAnyOrder(new CompositionLine(rose, 5), new CompositionLine(babysBreath, 2));
    }

    @Test
    void 単品を更新すると全属性が新しくなりIDは変わらない() {
        SupplierId supplierId = newSupplier();
        SupplierId other = suppliers.save(Supplier.register("南房総", null)).id();
        Item saved = items.save(Item.register("バラ", 7, 10, 2, supplierId));

        Item updated = items.update(saved.update("赤バラ", 5, 20, 3, other));

        assertThat(items.findById(saved.id())).contains(updated);
        assertThat(updated.id()).isEqualTo(saved.id());
        assertThat(items.findAll()).containsExactly(updated);
    }

    @Test
    void 単品名の重複は自分自身を除いて調べられる() {
        SupplierId supplierId = newSupplier();
        Item rose = items.save(Item.register("バラ", 7, 10, 2, supplierId));
        Item baby = items.save(Item.register("カスミ草", 5, 10, 2, supplierId));

        assertThat(items.existsByNameExcluding("バラ", rose.id())).isFalse();
        assertThat(items.existsByNameExcluding("バラ", baby.id())).isTrue();
        assertThat(items.existsByNameExcluding(" バラ ", baby.id())).isTrue();
        assertThat(items.existsByNameExcluding("存在しない名前", baby.id())).isFalse();
    }

    @Test
    void 商品を更新すると名前と価格と構成が置き換わり_ほかの商品は変わらない() {
        SupplierId supplierId = newSupplier();
        ItemId rose = items.save(Item.register("バラ", 7, 10, 2, supplierId)).id();
        ItemId baby = items.save(Item.register("カスミ草", 5, 10, 2, supplierId)).id();
        Product target = products.save(Product.register("バラの花束", 3000,
                List.of(new CompositionLine(rose, 5), new CompositionLine(baby, 2))));
        Product untouched = products.save(Product.register("カスミの花束", 1000,
                List.of(new CompositionLine(baby, 9))));

        Product updated = products.update(target.update("豪華なバラの花束", 4000,
                List.of(new CompositionLine(rose, 8))));

        assertThat(products.findById(target.id())).contains(updated);
        assertThat(products.findById(target.id()).orElseThrow().composition())
                .containsExactly(new CompositionLine(rose, 8));
        assertThat(products.findById(untouched.id())).contains(untouched);
    }

    /** 外部キー違反で失敗すること。巻き戻し（更新前が残ること）は、サービス層の @Transactional で担保する（このテストは、同じトランザクションの中なので確かめない）。 */
    @Test
    void 構成の更新が存在しない単品を指すと_外部キー違反で失敗する() {
        SupplierId supplierId = newSupplier();
        ItemId rose = items.save(Item.register("バラ", 7, 10, 2, supplierId)).id();
        Product saved = products.save(Product.register("バラの花束", 3000,
                List.of(new CompositionLine(rose, 5))));

        assertThatThrownBy(() -> products.update(saved.update("新名称", 1,
                List.of(new CompositionLine(new ItemId(9999L), 1)))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 存在しない単品の更新は_更新件数が0なので例外になる() {
        SupplierId supplierId = newSupplier();
        Item saved = items.save(Item.register("バラ", 7, 10, 2, supplierId));
        Item ghost = saved.update("幽霊", 7, 10, 2, supplierId).withId(new ItemId(9999L));

        assertThatThrownBy(() -> items.update(ghost))
                .isInstanceOf(org.springframework.dao.EmptyResultDataAccessException.class);
    }

    @Test
    void 存在しない商品の更新は_更新件数が0なので例外になり構成も触らない() {
        SupplierId supplierId = newSupplier();
        ItemId rose = items.save(Item.register("バラ", 7, 10, 2, supplierId)).id();
        Product saved = products.save(Product.register("バラの花束", 3000, List.of(new CompositionLine(rose, 5))));
        Product ghost = saved.update("幽霊", 1, List.of(new CompositionLine(rose, 1)))
                .withId(new com.example.bouquet.catalog.domain.model.product.ProductId(9999L));

        assertThatThrownBy(() -> products.update(ghost))
                .isInstanceOf(org.springframework.dao.EmptyResultDataAccessException.class);
        assertThat(products.findById(saved.id())).contains(saved);
    }

    @Test
    void 存在しない商品は空で返る() {
        assertThat(products.findById(new com.example.bouquet.catalog.domain.model.product.ProductId(9999L)))
                .isEmpty();
    }

    @Test
    void 存在しない単品を指す構成は外部キー違反になる() {
        assertThatThrownBy(() -> products.save(Product.register("謎の花束", 1000,
                List.of(new CompositionLine(new ItemId(9999L), 1)))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 商品の一覧は登録順に返る() {
        ItemId rose = items.save(Item.register("バラ", 7, 10, 2, newSupplier())).id();
        products.save(Product.register("A", 1000, List.of(new CompositionLine(rose, 1))));
        products.save(Product.register("B", 2000, List.of(new CompositionLine(rose, 2))));

        assertThat(products.findAll()).extracting(p -> p.name().value()).containsExactly("A", "B");
    }
}
