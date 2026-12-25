package com.example.bouquet.acceptance;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.domain.model.supplier.Supplier;
import com.example.bouquet.stock.application.StockService.ItemProjection;
import io.cucumber.spring.ScenarioScope;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDate;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 受入テストの準備と操作の補助
 *
 * <p>ステップ定義から呼ぶ。画面（MockMvc）への送信と、単品・仕入先の準備だけを持つ。業務ロジックは持たない。
 */
@Component
@ScenarioScope
public class AcceptanceFixtures {

    public static final String DEFAULT_SUPPLIER = "花市場";

    @Autowired
    MockMvc mvc;
    @Autowired
    CatalogService catalog;
    @Autowired
    AcceptanceContext ctx;
    @Autowired
    AcceptanceClock clock;

    /** 名前の仕入先の ID。なければ登録する。 */
    public long supplierId(String name) {
        for (Supplier supplier : catalog.listSuppliers()) {
            if (supplier.name().value().equals(name)) {
                return supplier.id().value();
            }
        }
        return catalog.registerSupplier(name, null).id().value();
    }

    public long registerItem(String name, int shelfLifeDays, int purchaseUnit, int leadTimeDays, String supplierName) {
        long id = catalog.registerItem(name, shelfLifeDays, purchaseUnit, leadTimeDays, supplierId(supplierName))
                .id().value();
        ctx.rememberItem(name, id);
        return id;
    }

    /** 画面に GET を送り、結果を記録する。在庫推移の画面なら、表示した在庫推移も記録する。 */
    @SuppressWarnings("unchecked")
    public MvcResult open(String path, String... params) throws Exception {
        MockHttpServletRequestBuilder request = get(path);
        for (int i = 0; i < params.length; i += 2) {
            request = request.param(params[i], params[i + 1]);
        }
        long start = System.nanoTime();
        MvcResult result = mvc.perform(request).andReturn();
        ctx.elapsedMillis((System.nanoTime() - start) / 1_000_000);
        ctx.result(result);
        var model = result.getModelAndView() == null ? null : result.getModelAndView().getModel();
        if (model != null && model.get("items") instanceof List<?> items && !items.isEmpty()
                && items.get(0) instanceof ItemProjection) {
            ctx.projections((List<ItemProjection>) items);
        }
        return result;
    }

    /** 画面に POST を送り、結果を記録する。送信中の例外は、失敗として記録する。 */
    public MvcResult submit(String path, String... params) {
        MockHttpServletRequestBuilder request = post(path);
        for (int i = 0; i < params.length; i += 2) {
            request = request.param(params[i], params[i + 1]);
        }
        ctx.failure(null);
        ctx.result(null);
        ctx.flashMessage(null);
        try {
            MvcResult result = mvc.perform(request).andReturn();
            ctx.result(result);
            Object message = result.getFlashMap().get("message");
            ctx.flashMessage(message == null ? null : message.toString());
        } catch (Exception e) {
            ctx.failure(e);
        }
        return ctx.result();
    }

    public String content() throws Exception {
        return ctx.result().getResponse().getContentAsString();
    }

    public LocalDate today() {
        return clock.today();
    }
}
