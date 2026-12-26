package com.example.bouquet.catalog.adapter.web;

import java.util.ArrayList;
import java.util.List;

/** 商品登録の入力 */
public class ProductForm {

    /** 構成の 1 行 */
    public static class Line {
        private String itemId = "";
        private String quantity = "";

        public String getItemId() { return itemId; }
        public void setItemId(String itemId) { this.itemId = itemId; }
        public String getQuantity() { return quantity; }
        public void setQuantity(String quantity) { this.quantity = quantity; }
    }

    private String name = "";
    private String price = "";
    private List<Line> lines = new ArrayList<>();

    /** 登録済みの商品の現在の名前・価格・構成を入力済みにした、更新の入力。 */
    public static ProductForm of(com.example.bouquet.catalog.domain.model.product.Product product) {
        ProductForm form = new ProductForm();
        form.name = product.name().value();
        form.price = String.valueOf(product.price().value());
        for (com.example.bouquet.catalog.domain.model.product.CompositionLine l : product.composition()) {
            Line line = new Line();
            line.itemId = String.valueOf(l.itemId().value());
            line.quantity = String.valueOf(l.quantity());
            form.lines.add(line);
        }
        return form;
    }

    public static ProductForm blank(int lineCount) {
        ProductForm form = new ProductForm();
        for (int i = 0; i < lineCount; i++) {
            form.lines.add(new Line());
        }
        return form;
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getPrice() { return price; }
    public void setPrice(String price) { this.price = price; }
    public List<Line> getLines() { return lines; }
    public void setLines(List<Line> lines) { this.lines = lines; }
}
