package com.example.bouquet.acceptance.catalog;

import com.example.bouquet.catalog.adapter.web.ItemForm;
import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.domain.model.item.Item;
import com.example.bouquet.catalog.domain.model.product.CompositionLine;
import com.example.bouquet.catalog.domain.model.product.Product;
import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.ja.かつ;
import io.cucumber.java.ja.ならば;
import io.cucumber.java.ja.もし;
import io.cucumber.java.ja.前提;
import io.cucumber.datatable.DataTable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.validation.BindingResult;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 単品・商品の登録の受入テストのステップ定義
 *
 * <p>ステップは薄く保つ。画面（MockMvc）に入力を送り、結果の画面と DB の状態を確かめる。業務ロジックは持たない。
 */
public class CatalogSteps {

    private static final Map<String, String> ITEM_FIELDS = Map.of(
            "単品名", "name", "品質維持日数", "shelfLifeDays", "購入単位", "purchaseUnit",
            "リードタイム", "leadTimeDays", "仕入先", "supplierId");

    @Autowired
    MockMvc mvc;
    @Autowired
    CatalogService service;
    @Autowired
    JdbcTemplate jdbc;

    private MvcResult result;
    private Map<String, String> submitted = new LinkedHashMap<>();
    private int itemsBefore;
    private int productsBefore;

    @Before
    public void 前にクリーンな状態にする() {
        クリーンな状態にする();
    }

    /** 後始末。同じ JVM の H2 を使う、ほかのテストに、データを残さない。 */
    @After
    public void クリーンな状態にする() {
        jdbc.update("DELETE FROM cat_product_composition");
        jdbc.update("DELETE FROM cat_product");
        jdbc.update("DELETE FROM cat_item");
        jdbc.update("DELETE FROM cat_supplier");
    }

    // ---- 前提 ----

    @前提("^仕入先「([^」]*)」が登録されている$")
    public void 仕入先が登録されている(String name) {
        service.registerSupplier(name, null);
    }

    @前提("^単品「([^」]*)」が登録されている$")
    public void 単品が登録されている(String name) {
        ensureSupplier();
        service.registerItem(name, 7, 10, 2, supplierId("花市場"));
    }

    @前提("^単品「([^」]*)」と単品「([^」]*)」が登録されている$")
    public void 単品が2つ登録されている(String first, String second) {
        ensureSupplier();
        service.registerItem(first, 7, 10, 2, supplierId("花市場"));
        service.registerItem(second, 5, 10, 2, supplierId("花市場"));
    }

    @前提("^商品「([^」]*)」が登録されている$")
    public void 商品が登録されている(String name) {
        ensureSupplier();
        long item = service.listItems().stream().filter(i -> i.name().value().equals("バラ")).findFirst()
                .map(i -> i.id().value())
                .orElseGet(() -> service.registerItem("バラ", 7, 10, 2, supplierId("花市場")).id().value());
        service.registerProduct(name, 3000,
                List.of(new CompositionLine(new com.example.bouquet.catalog.domain.model.item.ItemId(item), 5)));
    }

    // ---- 単品の登録 ----

    @もし("^単品名「([^」]*)」、品質維持日数 (-?\\d+)、購入単位 (-?\\d+)、リードタイム (-?\\d+)、仕入先「([^」]*)」で登録を指示する$")
    public void 単品の登録を指示する(String name, int shelfLife, int unit, int leadTime, String supplier) throws Exception {
        registerItem(name, String.valueOf(shelfLife), String.valueOf(unit), String.valueOf(leadTime),
                String.valueOf(supplierId(supplier)));
    }

    @もし("^単品名「([^」]*)」で登録を指示する$")
    public void 単品名だけ変えて登録を指示する(String name) throws Exception {
        registerItem(name, "7", "10", "2", String.valueOf(supplierId("花市場")));
    }

    @もし("^項目「([^」]*)」だけを空にして登録を指示する$")
    public void 項目を空にして登録を指示する(String label) throws Exception {
        Map<String, String> values = new LinkedHashMap<>(Map.of(
                "name", "バラ", "shelfLifeDays", "7", "purchaseUnit", "10", "leadTimeDays", "2",
                "supplierId", String.valueOf(supplierId("花市場"))));
        values.put(ITEM_FIELDS.get(label), "");
        registerItem(values.get("name"), values.get("shelfLifeDays"), values.get("purchaseUnit"),
                values.get("leadTimeDays"), values.get("supplierId"));
    }

    @もし("^項目「([^」]*)」に「([^」]*)」を入力して登録を指示する$")
    public void 項目に値を入力して登録を指示する(String label, String value) throws Exception {
        Map<String, String> values = new LinkedHashMap<>(Map.of(
                "name", "バラ", "shelfLifeDays", "7", "purchaseUnit", "10", "leadTimeDays", "2",
                "supplierId", String.valueOf(supplierId("花市場"))));
        values.put(ITEM_FIELDS.get(label), value);
        registerItem(values.get("name"), values.get("shelfLifeDays"), values.get("purchaseUnit"),
                values.get("leadTimeDays"), values.get("supplierId"));
    }

    @もし("仕入先を 2 つ指定して登録を指示する")
    public void 仕入先を2つ指定して登録を指示する() throws Exception {
        itemsBefore = service.listItems().size();
        MockHttpServletRequestBuilder request = post("/admin/items")
                .param("name", "バラ").param("shelfLifeDays", "7").param("purchaseUnit", "10")
                .param("leadTimeDays", "2").param("supplierId", "1", "2");
        result = mvc.perform(request).andReturn();
    }

    @ならば("^単品「([^」]*)」が登録される$")
    public void 単品が登録される(String name) {
        assertThat(result.getResponse().getStatus()).isEqualTo(302);
        assertThat(service.listItems()).extracting(i -> i.name().value()).contains(name.strip());
    }

    @かつ("^単品の一覧に「([^」]*)」が表示される$")
    public void 単品の一覧に表示される(String name) throws Exception {
        String html = mvc.perform(get("/admin/items")).andReturn().getResponse().getContentAsString();
        assertThat(html).contains(name);
    }

    @ならば("^項目「([^」]*)」が未入力であることが示される$")
    public void 項目が未入力であることが示される(String label) {
        assertThat(fieldErrors(ITEM_FIELDS.get(label))).isNotEmpty();
    }

    @ならば("^項目「([^」]*)」が 1 以上の整数でないことが示される$")
    public void 項目が整数でないことが示される(String label) {
        assertThat(fieldErrors(ITEM_FIELDS.get(label))).anyMatch(m -> m.contains("1 以上の整数"));
    }

    @かつ("単品は登録されない")
    public void 単品は登録されない() {
        assertThat(service.listItems()).hasSize(itemsBefore);
    }

    @ならば("登録されない")
    public void 登録されない() {
        assertThat(service.listItems()).hasSize(itemsBefore);
    }

    @かつ("入力した他の項目の値は保持される")
    public void 他の項目の値は保持される() {
        ItemForm form = (ItemForm) result.getModelAndView().getModel().get("form");
        Map<String, String> kept = Map.of("shelfLifeDays", form.getShelfLifeDays(), "purchaseUnit", form.getPurchaseUnit(),
                "leadTimeDays", form.getLeadTimeDays(), "supplierId", form.getSupplierId(), "name", form.getName());
        submitted.forEach((field, value) -> {
            if (!value.isEmpty()) {
                assertThat(kept.get(field)).isEqualTo(value);
            }
        });
    }

    @ならば("単品名が重複していることが示される")
    public void 単品名が重複していることが示される() {
        assertThat(fieldErrors("name")).anyMatch(m -> m.contains("同じ名前"));
    }

    @かつ("^単品「([^」]*)」は 1 件のままである$")
    public void 単品は1件のままである(String name) {
        assertThat(service.listItems()).filteredOn(i -> i.name().value().equals(name)).hasSize(1);
    }

    // ---- 商品の登録 ----

    @もし("^商品名「([^」]*)」、価格 (-?\\d+) 円、構成(.*)で登録を指示する$")
    public void 商品の登録を指示する(String name, int price, String composition) throws Exception {
        productsBefore = service.listProducts().size();
        MockHttpServletRequestBuilder request = post("/admin/products")
                .param("name", name).param("price", String.valueOf(price));
        List<String[]> lines = parseComposition(composition.strip());
        for (int i = 0; i < lines.size(); i++) {
            request.param("lines[" + i + "].itemId", lines.get(i)[0]);
            request.param("lines[" + i + "].quantity", lines.get(i)[1]);
        }
        result = mvc.perform(request).andReturn();
    }

    @ならば("^商品「([^」]*)」が登録される$")
    public void 商品が登録される(String name) {
        assertThat(result.getResponse().getStatus()).isEqualTo(302);
        assertThat(service.listProducts()).extracting(p -> p.name().value()).contains(name);
    }

    @かつ("^商品「([^」]*)」の構成は(.*)である$")
    public void 商品の構成(String name, String composition) {
        Product product = service.listProducts().stream().filter(p -> p.name().value().equals(name)).findFirst()
                .orElseThrow();
        Map<String, Integer> actual = product.composition().stream().collect(Collectors.toMap(
                l -> itemName(l.itemId().value()), CompositionLine::quantity));
        Map<String, Integer> expected = new LinkedHashMap<>();
        Matcher m = Pattern.compile("「([^」]*)」(\\d+) 本").matcher(composition);
        while (m.find()) {
            expected.put(m.group(1), Integer.parseInt(m.group(2)));
        }
        assertThat(actual).containsExactlyInAnyOrderEntriesOf(expected);
    }

    @ならば("構成が 1 行以上必要であることが示される")
    public void 構成が必要であることが示される() {
        assertThat(globalErrors()).anyMatch(m -> m.contains("1 行以上"));
    }

    @ならば("^単品「([^」]*)」が重複していることが示される$")
    public void 構成の単品が重複していることが示される(String name) {
        assertThat(globalErrors()).anyMatch(m -> m.contains("重複"));
    }

    @ならば("^単品「([^」]*)」が登録されていないことが示される$")
    public void 構成の単品が登録されていないことが示される(String name) {
        assertThat(globalErrors()).anyMatch(m -> m.contains("登録されていない単品"));
    }

    @ならば("構成の数量が 1 以上の整数でないことが示される")
    public void 構成の数量が整数でないことが示される() {
        assertThat(fieldErrors("lines[0].quantity")).anyMatch(m -> m.contains("1 以上の整数"));
    }

    @ならば("価格が 0 以上でないことが示される")
    public void 価格が0以上でないことが示される() {
        assertThat(fieldErrors("price")).anyMatch(m -> m.contains("0 以上"));
    }

    @かつ("商品は登録されない")
    public void 商品は登録されない() {
        assertThat(service.listProducts()).hasSize(productsBefore);
    }

    @もし("商品一覧を表示する")
    public void 商品一覧を表示する() throws Exception {
        result = mvc.perform(get("/admin/products")).andReturn();
    }

    @ならば("^商品「([^」]*)」が注文できる商品として表示される$")
    public void 商品が表示される(String name) throws Exception {
        assertThat(result.getResponse().getContentAsString()).contains(name);
    }

    // ---- 単品・商品の更新（US-02・US-04） ----

    @もし("^単品「([^」]*)」を、単品名「([^」]*)」、品質維持日数 (-?\\d+)、購入単位 (-?\\d+)、リードタイム (-?\\d+)、仕入先「([^」]*)」で更新する$")
    public void 単品を更新する(String current, String name, int shelfLife, int unit, int leadTime, String supplier)
            throws Exception {
        long supplierId = service.listSuppliers().stream().filter(s -> s.name().value().equals(supplier)).findFirst()
                .map(s -> s.id().value()).orElseGet(() -> service.registerSupplier(supplier, null).id().value());
        result = mvc.perform(post("/admin/items/" + itemId(current))
                .param("name", name).param("shelfLifeDays", String.valueOf(shelfLife))
                .param("purchaseUnit", String.valueOf(unit)).param("leadTimeDays", String.valueOf(leadTime))
                .param("supplierId", String.valueOf(supplierId))).andReturn();
    }

    @ならば("^単品「([^」]*)」の属性は、品質維持日数 (\\d+)、購入単位 (\\d+)、リードタイム (\\d+)、仕入先「([^」]*)」(?:になる|のままである)$")
    public void 単品の属性(String name, int shelfLife, int unit, int leadTime, String supplier) {
        var info = service.listItemInfos().stream().filter(i -> i.name().equals(name)).findFirst().orElseThrow();
        assertThat(info.shelfLifeDays()).isEqualTo(shelfLife);
        assertThat(info.purchaseUnit()).isEqualTo(unit);
        assertThat(info.leadTimeDays()).isEqualTo(leadTime);
        assertThat(service.listSuppliers()).filteredOn(s -> s.id().value() == info.supplierId())
                .extracting(s -> s.name().value()).containsExactly(supplier);
    }

    @もし("^商品「([^」]*)」を、商品名「([^」]*)」、価格 (-?\\d+) 円、構成(.*)で更新する$")
    public void 商品を更新する(String current, String name, int price, String composition) throws Exception {
        updateProduct(current, name, price, composition);
    }

    @前提("^商品「([^」]*)」を、商品名「([^」]*)」、価格 (-?\\d+) 円、構成(.*)で更新している$")
    public void 商品を更新している(String current, String name, int price, String composition) throws Exception {
        updateProduct(current, name, price, composition);
    }

    @ならば("^商品「([^」]*)」の価格は (\\d+) 円である$")
    public void 商品の価格(String name, int price) {
        assertThat(service.listProducts()).filteredOn(p -> p.name().value().equals(name))
                .singleElement().satisfies(p -> assertThat(p.price().value()).isEqualTo(price));
    }

    private void updateProduct(String current, String name, int price, String composition) throws Exception {
        long productId = service.listProducts().stream().filter(p -> p.name().value().equals(current)).findFirst()
                .orElseThrow().id().value();
        MockHttpServletRequestBuilder request = post("/admin/products/" + productId)
                .param("name", name).param("price", String.valueOf(price));
        List<String[]> lines = parseComposition(composition.strip());
        for (int i = 0; i < lines.size(); i++) {
            request.param("lines[" + i + "].itemId", lines.get(i)[0]);
            request.param("lines[" + i + "].quantity", lines.get(i)[1]);
        }
        result = mvc.perform(request).andReturn();
    }

    // ---- 補助 ----

    private void registerItem(String name, String shelfLife, String unit, String leadTime, String supplier)
            throws Exception {
        itemsBefore = service.listItems().size();
        submitted = new LinkedHashMap<>();
        submitted.put("name", name);
        submitted.put("shelfLifeDays", shelfLife);
        submitted.put("purchaseUnit", unit);
        submitted.put("leadTimeDays", leadTime);
        submitted.put("supplierId", supplier);
        MockHttpServletRequestBuilder request = post("/admin/items");
        submitted.forEach(request::param);
        result = mvc.perform(request).andReturn();
    }

    private List<String[]> parseComposition(String composition) {
        List<String[]> lines = new ArrayList<>();
        Matcher m = Pattern.compile("「([^」]*)」(-?\\d+) 本").matcher(composition);
        while (m.find()) {
            lines.add(new String[] {String.valueOf(itemId(m.group(1))), m.group(2)});
        }
        return lines;
    }

    /** 登録済みの単品名から ID を引く。登録されていない単品は、存在しない ID にする。 */
    private long itemId(String name) {
        return service.listItems().stream().filter(i -> i.name().value().equals(name)).findFirst()
                .map(i -> i.id().value()).orElse(999_999L);
    }

    private String itemName(long id) {
        return service.listItems().stream().filter(i -> i.id().value() == id).findFirst()
                .map(Item::name).map(n -> n.value()).orElse("?");
    }

    private long supplierId(String name) {
        return service.listSuppliers().stream().filter(s -> s.name().value().equals(name)).findFirst().orElseThrow()
                .id().value();
    }

    private void ensureSupplier() {
        if (service.listSuppliers().isEmpty()) {
            service.registerSupplier("花市場", null);
        }
    }

    private BindingResult bindingResult() {
        return (BindingResult) result.getModelAndView().getModel().get(BindingResult.MODEL_KEY_PREFIX + "form");
    }

    private List<String> fieldErrors(String field) {
        return bindingResult().getFieldErrors(field).stream().map(e -> e.getDefaultMessage()).toList();
    }

    private List<String> globalErrors() {
        return bindingResult().getGlobalErrors().stream().map(e -> e.getDefaultMessage()).toList();
    }
}
