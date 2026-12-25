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
