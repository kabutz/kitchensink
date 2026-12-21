// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.PayableInvoiceLineRequest;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.payables.internal.PayablesTestApplication;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** Exercises payables screens and one administrator write with PRG. */
@SpringBootTest(classes = PayablesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:payables_web;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/payables/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class PayablesWebTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired MockMvc mvc;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private ProcurementService procurement;
    @Autowired private PayablesService payables;
    @Autowired private JdbcTemplate jdbc;

    /** Renders index/aging and posts settings update with redirect. */
    @Test
    void rendersPayablesWorkbenchAndSavesSettings() throws Exception {
        mvc.perform(get("/payables").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("class=\"ks-app-shell\"")))
                .andExpect(content().string(containsString("aria-current=\"page\"")))
                .andExpect(content().string(containsString("Payables")))
                .andExpect(content().string(containsString("Match settings")));
        mvc.perform(get("/payables/aging").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("AP aging")));
        mvc.perform(get("/payables/proposals").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Payment proposals")));
        mvc.perform(get("/payables/statements").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Supplier statement")));
        mvc.perform(post("/payables/settings").sessionAttr("persona", "admin")
                        .param("quantityTolerancePercent", "2.5")
                        .param("priceTolerancePercent", "1.0")
                        .param("approvalLimit", "5000.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/payables"));
        mvc.perform(get("/payables").sessionAttr("persona", "admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("5000.00")));
    }

    @Test
    void invoiceDetailDisplaysPersistedReceiptAllocations() throws Exception {
        String suffix = Integer.toString(RUN.incrementAndGet());
        String supplierReference = "AP-WEB-SUP-" + suffix;
        long supplierId = crm.createAccount(ADMIN, 1, supplierReference, "Payables web supplier " + suffix,
                AccountType.ORGANIZATION, null, null, "AP-WEB-VENDOR-" + suffix);
        String family = "AP-WEB-FAM-" + suffix;
        String category = "AP-WEB-CAT-" + suffix;
        catalog.createFamily(ADMIN, 1, family, "Payables web family " + suffix);
        catalog.createCategory(ADMIN, 1, category, "Payables web category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        long skuId = catalog.createProduct(ADMIN, 1, "AP-WEB-SKU-" + suffix, "Payables web part " + suffix,
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        String taxCategory = "AP-WEB-VAT-" + suffix;
        pricing.createTaxCategory(ADMIN, 1, taxCategory, "Payables web VAT " + suffix);
        pricing.createTaxRule(ADMIN, 1, taxCategory, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        procurement.configure(ADMIN, 1, new BigDecimal("10000.00"), new BigDecimal("5.00"));
        payables.configure(ADMIN, 1, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("10000.00"));
        platform.createLocalPersona(ADMIN, "ap-web-approver-" + suffix,
                "Payables web approver " + suffix, Actor.Role.ADMIN);
        long orderId = procurement.createPurchaseOrder(ADMIN, 1, "AP-WEB-PO-" + suffix,
                supplierId, "EUR", DATE,
                List.of(new PurchaseOrderLineRequest(skuId, new BigDecimal("4"), "EA",
                        new BigDecimal("10.00"), "Payables web line " + suffix)));
        procurement.submitPurchaseOrder(ADMIN, 1, orderId);
        procurement.approvePurchaseOrder(new Actor("ap-web-approver-" + suffix, Actor.Role.ADMIN),
                1, orderId, "Within limit");
        procurement.acknowledgePurchaseOrder(ADMIN, 1, orderId, "AP-WEB-ACK-" + suffix, DATE);
        long receiptId = procurement.recordReceipt(ADMIN, 1, orderId, "AP-WEB-RCV-" + suffix,
                "AP-WEB-RCV-KEY-" + suffix, DATE,
                List.of(new PurchaseReceiptLineRequest(1, new BigDecimal("4"), "EA", null, null)));
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "AP-WEB-INV-" + suffix,
                "AP-WEB-INV-KEY-" + suffix, supplierId, orderId, DATE, "AP-WEB-SUP-INV-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("4"), new BigDecimal("10.00"),
                        taxCategory, receiptId, 1)));

        mvc.perform(get("/payables/invoices/" + invoiceId).sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Receipt allocations")))
                .andExpect(content().string(containsString(Long.toString(receiptId))))
                .andExpect(content().string(containsString("4.000000")))
                .andExpect(content().string(containsString("—")))
                .andExpect(content().string(containsString("Functional-currency source amount")));
    }
}
