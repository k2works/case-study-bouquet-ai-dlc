package com.example.bouquet.acceptance;

import com.example.bouquet.stock.application.StockService.ItemProjection;
import io.cucumber.spring.ScenarioScope;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.MvcResult;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * シナリオの状態
 *
 * <p>ステップ定義のクラスをまたいで、シナリオの間だけ共有する。業務ロジックは持たない。
 */
@Component
@ScenarioScope
public class AcceptanceContext {

    /** 直近に触れた単品名。「出荷日 … の確保を要求する」のように、単品を省いたステップが使う。 */
    private String currentItem;
    private MvcResult result;
    private Exception failure;
    private Object outcome;
    private List<ItemProjection> projections = List.of();
    private long elapsedMillis;
    private Long lastPurchaseOrderId;
    private String flashMessage;

    private final Map<String, Long> itemIds = new HashMap<>();
    private final Map<String, Long> marks = new HashMap<>();
    private final Map<String, Long> productIds = new HashMap<>();
    private final Map<String, Long> customerIds = new HashMap<>();
    private long nextOrderId = 1;
    private long nextSyntheticPurchaseOrderId = 900_000;


    // シナリオスコープのクラスは、プロキシ越しに使われる。フィールドを直接読み書きせず、必ずメソッドを通す。
    public String currentItem() { return currentItem; }
    public MvcResult result() { return result; }
    public void result(MvcResult value) { this.result = value; }
    public Exception failure() { return failure; }
    public void failure(Exception value) { this.failure = value; }
    public Object outcome() { return outcome; }
    public void outcome(Object value) { this.outcome = value; }
    public List<ItemProjection> projections() { return projections; }
    public void projections(List<ItemProjection> value) { this.projections = value; }
    public long elapsedMillis() { return elapsedMillis; }
    public void elapsedMillis(long value) { this.elapsedMillis = value; }
    public Long lastPurchaseOrderId() { return lastPurchaseOrderId; }
    public void lastPurchaseOrderId(Long value) { this.lastPurchaseOrderId = value; }
    public String flashMessage() { return flashMessage; }
    public void flashMessage(String value) { this.flashMessage = value; }

    public void rememberItem(String name, long id) {
        itemIds.put(name, id);
        currentItem = name;
    }

    public long itemId(String name) {
        Long id = itemIds.get(name);
        if (id == null) {
            throw new IllegalStateException("単品「" + name + "」が登録されていません");
        }
        currentItem = name;
        return id;
    }

    public void rememberProduct(String name, long id) {
        productIds.put(name, id);
    }

    public long productId(String name) {
        Long id = productIds.get(name);
        if (id == null) {
            throw new IllegalStateException("商品「" + name + "」が登録されていません");
        }
        return id;
    }

    /** ログインのない得意先（電話の客）の ID を、氏名で覚える。ログインのある得意先は AcceptanceActors が持つ。 */
    public void rememberCustomer(String name, long id) {
        customerIds.put(name, id);
    }

    public long customerId(String name) {
        Long id = customerIds.get(name);
        if (id == null) {
            throw new IllegalStateException("得意先「" + name + "」が登録されていません");
        }
        return id;
    }

    public boolean hasCustomer(String name) {
        return customerIds.containsKey(name);
    }

    public boolean hasItem(String name) {
        return itemIds.containsKey(name);
    }

    public long currentItemId() {
        if (currentItem == null) {
            throw new IllegalStateException("単品が指定されていません");
        }
        return itemId(currentItem);
    }

    public long nextOrderId() {
        return nextOrderId++;
    }

    public long nextSyntheticPurchaseOrderId() {
        return nextSyntheticPurchaseOrderId++;
    }

    /** 操作の前の値を覚える。後で「増えない」「変わらない」を確かめる。 */
    public void mark(String key, long value) {
        marks.put(key, value);
    }

    public long marked(String key) {
        Long value = marks.get(key);
        if (value == null) {
            throw new IllegalStateException("操作の前の値が記録されていません: " + key);
        }
        return value;
    }
}
