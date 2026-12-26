package com.example.bouquet.catalog.application;

import com.example.bouquet.catalog.domain.model.DomainViolation;
import com.example.bouquet.catalog.domain.model.item.Item;
import com.example.bouquet.catalog.domain.model.item.ItemId;
import com.example.bouquet.catalog.domain.model.item.ItemRepository;
import com.example.bouquet.catalog.domain.model.product.CompositionLine;
import com.example.bouquet.catalog.domain.model.product.Product;
import com.example.bouquet.catalog.domain.model.product.ProductId;
import com.example.bouquet.catalog.domain.model.product.ProductRepository;
import com.example.bouquet.catalog.domain.model.supplier.Supplier;
import com.example.bouquet.catalog.domain.model.supplier.SupplierId;
import com.example.bouquet.catalog.domain.model.supplier.SupplierRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import org.jmolecules.architecture.hexagonal.PrimaryPort;

/**
 * 商品カタログ
 *
 * <p>仕入先・単品・商品の登録と一覧。集約の外にまたがる検査（単品名の重複、仕入先・単品の存在）を行う。
 */
@Service
@Transactional
@PrimaryPort
public class CatalogService {

    private final SupplierRepository suppliers;
    private final ItemRepository items;
    private final ProductRepository products;

    public CatalogService(SupplierRepository suppliers, ItemRepository items, ProductRepository products) {
        this.suppliers = suppliers;
        this.items = items;
        this.products = products;
    }

    /** 仕入先を登録する。 */
    public Supplier registerSupplier(String name, String contact) {
        return suppliers.save(Supplier.register(name, contact));
    }

    /** 単品を登録する。単品名の重複と、仕入先の存在を検査する。 */
    public Item registerItem(String name, int shelfLifeDays, int purchaseUnit, int leadTimeDays,
            Long supplierId) {
        SupplierId supplier = supplierId == null ? null : new SupplierId(supplierId);
        Item item = Item.register(name, shelfLifeDays, purchaseUnit, leadTimeDays, supplier);
        if (suppliers.findById(supplier).isEmpty()) {
            throw new DomainViolation("supplierId", "登録されていない仕入先です");
        }
        if (items.existsByName(item.name().value())) {
            throw new DomainViolation("name", "同じ名前の単品がすでにあります");
        }
        return items.save(item);
    }

    /** 商品を登録する。構成の単品が登録済みであることを検査する。 */
    public Product registerProduct(String name, int price, List<CompositionLine> composition) {
        Product product = Product.register(name, price, composition);
        for (CompositionLine line : product.composition()) {
            if (!items.existsById(line.itemId())) {
                throw new DomainViolation("composition", "登録されていない単品が含まれています");
            }
        }
        return products.save(product);
    }

    /** 単品を ID で探す（更新の画面の初期値）。 */
    @Transactional(readOnly = true)
    public java.util.Optional<Item> findItem(long itemId) {
        return items.findById(new ItemId(itemId));
    }

    /** 商品を ID で探す（更新の画面の初期値）。 */
    @Transactional(readOnly = true)
    public java.util.Optional<Product> findProduct(long productId) {
        return products.findById(new ProductId(productId));
    }

    /**
     * 単品の属性を更新する（US-02）。すでにあるロットの期限と確保は変わらない（期限は入荷の時点で確定している）。
     * 単品名の重複は、自分自身を除いて検査する。
     */
    public Item updateItem(long itemId, String name, int shelfLifeDays, int purchaseUnit, int leadTimeDays,
            Long supplierId) {
        Item current = items.findById(new ItemId(itemId))
                .orElseThrow(() -> new DomainViolation("itemId", "登録されていない単品です"));
        SupplierId supplier = supplierId == null ? null : new SupplierId(supplierId);
        Item updated = current.update(name, shelfLifeDays, purchaseUnit, leadTimeDays, supplier);
        if (suppliers.findById(supplier).isEmpty()) {
            throw new DomainViolation("supplierId", "登録されていない仕入先です");
        }
        if (items.existsByNameExcluding(updated.name().value(), updated.id())) {
            throw new DomainViolation("name", "同じ名前の単品がすでにあります");
        }
        return items.update(updated);
    }

    /**
     * 商品の名前・価格・構成を更新する（US-04）。登録済みの受注は受注時の構成を複写しているので、影響を受けない。
     */
    public Product updateProduct(long productId, String name, int price, List<CompositionLine> composition) {
        Product current = products.findById(new ProductId(productId))
                .orElseThrow(() -> new DomainViolation("productId", "登録されていない商品です"));
        Product updated = current.update(name, price, composition);
        for (CompositionLine line : updated.composition()) {
            if (!items.existsById(line.itemId())) {
                throw new DomainViolation("composition", "登録されていない単品が含まれています");
            }
        }
        return products.update(updated);
    }

    /**
     * 他の Unit が読む、単品の属性（読み取り専用の契約。P5）。ドメインの型は渡さない。
     */
    public record ItemInfo(long itemId, String name, int shelfLifeDays, int purchaseUnit, int leadTimeDays,
                           long supplierId) {
    }

    /** 他の Unit が読む、商品の属性と構成（読み取り専用の契約。ドメインの型は渡さない）。 */
    public record ProductInfo(long productId, String name, int price, List<ProductLine> lines) {
    }

    /** 商品の構成の 1 行（単品と数量）。 */
    public record ProductLine(long itemId, int quantity) {
    }

    /** 商品の属性と構成を読む。登録されていなければ空。 */
    @Transactional(readOnly = true)
    public java.util.Optional<ProductInfo> findProductInfo(long productId) {
        return products.findAll().stream().filter(p -> p.id().value() == productId).findFirst()
                .map(CatalogService::toInfo);
    }

    /** すべての商品の属性と構成を、商品 ID の順に読む。 */
    @Transactional(readOnly = true)
    public List<ProductInfo> listProductInfos() {
        return products.findAll().stream().map(CatalogService::toInfo).toList();
    }

    private static ProductInfo toInfo(Product product) {
        return new ProductInfo(product.id().value(), product.name().value(), product.price().value(),
                product.composition().stream().map(l -> new ProductLine(l.itemId().value(), l.quantity())).toList());
    }

    /** 他の Unit が読む、仕入先の属性（読み取り専用の契約）。 */
    public record SupplierInfo(long supplierId, String name) {
    }

    /** すべての仕入先の属性を、仕入先 ID の順に読む。 */
    @Transactional(readOnly = true)
    public List<SupplierInfo> listSupplierInfos() {
        return suppliers.findAll().stream()
                .map(s -> new SupplierInfo(s.id().value(), s.name().value())).toList();
    }

    /** 単品の属性を読む。登録されていなければ空。 */
    @Transactional(readOnly = true)
    public java.util.Optional<ItemInfo> findItemInfo(long itemId) {
        return items.findById(new com.example.bouquet.catalog.domain.model.item.ItemId(itemId))
                .map(CatalogService::toInfo);
    }

    /** すべての単品の属性を、単品 ID の順に読む。 */
    @Transactional(readOnly = true)
    public List<ItemInfo> listItemInfos() {
        return items.findAll().stream().map(CatalogService::toInfo).toList();
    }

    private static ItemInfo toInfo(Item item) {
        return new ItemInfo(item.id().value(), item.name().value(), item.shelfLifeDays().value(),
                item.purchaseUnit().value(), item.leadTimeDays().value(), item.supplierId().value());
    }

    @Transactional(readOnly = true)
    public List<Supplier> listSuppliers() {
        return suppliers.findAll();
    }

    @Transactional(readOnly = true)
    public List<Item> listItems() {
        return items.findAll();
    }

    @Transactional(readOnly = true)
    public List<Product> listProducts() {
        return products.findAll();
    }
}
