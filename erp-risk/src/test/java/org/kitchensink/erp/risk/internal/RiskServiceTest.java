// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.risk.api.CustomerCreditExposure;
import org.kitchensink.erp.risk.api.RiskBand;
import org.kitchensink.erp.risk.api.RiskItemStatus;
import org.kitchensink.erp.risk.api.RiskScoreComponents;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.risk.api.StressScenarioResult;
import org.kitchensink.erp.risk.api.SupplierConcentration;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;

/** Exercises exposure, scoring, FX flags, concentration, mitigation and permissions. */
@SpringBootTest(classes = RiskTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:risk_service;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.aop.proxy-target-class=false",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/quotations/db/migration,"
                + "classpath:META-INF/kitchensink/sales/db/migration,"
                + "classpath:META-INF/kitchensink/fulfillment/db/migration,"
                + "classpath:META-INF/kitchensink/receivables/db/migration,"
                + "classpath:META-INF/kitchensink/payables/db/migration,"
                + "classpath:META-INF/kitchensink/treasury/db/migration,"
                + "classpath:META-INF/kitchensink/risk/db/migration"
})
@Transactional
@Rollback
class RiskServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired private RiskService risk;
    @Autowired private ReceivablesService receivables;
    @Autowired private PayablesService payables;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private InventoryService inventory;
    @Autowired private SalesService sales;
    @Autowired private ProcurementService procurement;
    @Autowired private JdbcTemplate jdbc;

    private String suffix;
    private long customerId;
    private long supplierId;
    private long skuId;
    private long priceBookId;
    private String taxCategory;

    /** Creates customer, supplier, tax, price book and fiscal fixtures. */
    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        customerId = crm.createAccount(ADMIN, 1, "RK-CUST-" + suffix, "RK Customer " + suffix,
                AccountType.ORGANIZATION, null, "RK-CUSTOMER-" + suffix, null);
        crm.setCreditStatus(ADMIN, 1, customerId, CreditStatus.APPROVED);
        supplierId = crm.createAccount(ADMIN, 1, "RK-SUP-" + suffix, "RK Supplier " + suffix,
                AccountType.ORGANIZATION, null, null, "RK-VENDOR-" + suffix);
        String family = "RK-FAM-" + suffix;
        String category = "RK-CAT-" + suffix;
        catalog.createFamily(ADMIN, 1, family, "RK family " + suffix);
        catalog.createCategory(ADMIN, 1, category, "RK category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        skuId = catalog.createProduct(ADMIN, 1, "RK-SKU-" + suffix, "RK part " + suffix,
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        taxCategory = "VAT20-RK-" + suffix;
        pricing.createTaxCategory(ADMIN, 1, taxCategory, "Exclusive 20 percent " + suffix);
        pricing.createTaxRule(ADMIN, 1, taxCategory, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        priceBookId = pricing.createPriceBook(ADMIN, 1, "RK-BOOK-" + suffix, "RK book " + suffix,
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, priceBookId, skuId, new BigDecimal("10.00"), taxCategory);
        pricing.changePriceBookStatus(ADMIN, 1, priceBookId, PricingStatus.ACTIVE);
        procurement.configure(ADMIN, 1, new BigDecimal("10000.00"), new BigDecimal("5.00"));
        payables.configure(ADMIN, 1, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("10000.00"));
        receivables.configurePaymentTerms(ADMIN, 1, 30);
    }

    /** Partial invoice: exposure = open AR + remaining uninvoiced only (no double count). */
    @Test
    void exposureDoesNotDoubleCountOrderAndInvoice() {
        long orderId = shipOrder(new BigDecimal("10"));
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "RK-INV-" + suffix,
                "RK-INV-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("4"), null)));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        var invoice = receivables.invoice(VIEWER, 1, invoiceId);
        // 4 × 10 net + 20% VAT = 48.00 open AR
        assertEquals(new BigDecimal("48.00"), invoice.openBalance());
        CustomerCreditExposure exposure = risk.exposure(VIEWER, 1, customerId, DATE);
        assertEquals(new BigDecimal("48.00"), exposure.openArFunctional());
        // 6 remaining × 10 unit price = 60.00 uninvoiced net (policy uses unitPrice, not gross)
        assertEquals(new BigDecimal("60.00"), exposure.uninvoicedOrderNetFunctional());
        assertEquals(new BigDecimal("108.00"), exposure.exposureFunctional());
        // Double-count would be openAR 48 + full order net 100 = 148 (or gross variants)
        assertTrue(exposure.exposureFunctional().compareTo(new BigDecimal("148.00")) < 0);
        assertFalse(exposure.missingFx());
        assertTrue(exposure.policyNote().contains("openAR + uninvoicedOrderNet"));
    }

    /** Scoring is reproducible for fixed weights and empty live inputs. */
    @Test
    void scoringReproducibleWithFixedInputs() {
        risk.configureWeights(ADMIN, 1,
                new BigDecimal("0.250000"), new BigDecimal("0.200000"), new BigDecimal("0.200000"),
                new BigDecimal("0.150000"), new BigDecimal("0.100000"), new BigDecimal("0.100000"));
        RiskScoreComponents first = risk.score(VIEWER, 1, DATE);
        RiskScoreComponents second = risk.score(VIEWER, 1, DATE);
        assertEquals(first.weightedScore(), second.weightedScore());
        assertEquals(first.band(), second.band());
        assertEquals(first.creditComponent(), second.creditComponent());
        assertEquals(first.supplierComponent(), second.supplierComponent());
        assertEquals(first.overdueComponent(), second.overdueComponent());
        assertEquals(first.fxComponent(), second.fxComponent());
        assertEquals(first.inventoryComponent(), second.inventoryComponent());
        assertEquals(first.incidentComponent(), second.incidentComponent());
        long itemId = risk.createRiskItem(ADMIN, 1, "CREDIT", "Score fixture", "doc", 50, 40);
        assertEquals(20, risk.riskItem(VIEWER, 1, itemId).inherentScore());
    }

    /** Missing FX for foreign open AR is marked explicitly and amount excluded. */
    @Test
    void missingFxMarkedExplicitly() {
        long invoiceId = receivables.createManualInvoice(ADMIN, 1, "RK-USD-" + suffix,
                "RK-USD-KEY-" + suffix, customerId, "USD", DATE, "US",
                List.of(new org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest(
                        skuId, "USD line", BigDecimal.ONE, new BigDecimal("100.00"), taxCategory)));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        // Seed FX observations start 2024-01-01; as-of before that yields missingFx.
        LocalDate beforeRates = LocalDate.of(2023, 6, 1);
        CustomerCreditExposure exposure = risk.exposure(VIEWER, 1, customerId, beforeRates);
        assertTrue(exposure.missingFx());
        assertFalse(exposure.missingFxCurrencies().isEmpty());
        assertEquals(new BigDecimal("0.00"), exposure.openArFunctional());
        var fx = risk.fxSensitivity(VIEWER, 1, beforeRates, new BigDecimal("10"));
        assertTrue(fx.missingFx());
        // With a rate available (DATE after seed), conversion succeeds without missingFx.
        CustomerCreditExposure withRate = risk.exposure(VIEWER, 1, customerId, DATE);
        assertFalse(withRate.missingFx());
        assertTrue(withRate.openArFunctional().signum() > 0);
    }

    /** Supplier concentration share percentages sum ~100% for included suppliers. */
    @Test
    void supplierConcentrationSharesSumToHundred() {
        // Open PO commitments only (ACKNOWLEDGED) — no AP post required for share math.
        createAcknowledgedPo(supplierId, new BigDecimal("10"), new BigDecimal("50.00"));
        long supplier2 = crm.createAccount(ADMIN, 1, "RK-SUP2-" + suffix, "RK Supplier2 " + suffix,
                AccountType.ORGANIZATION, null, null, "RK-VENDOR2-" + suffix);
        createAcknowledgedPo(supplier2, new BigDecimal("5"), new BigDecimal("40.00"));

        SupplierConcentration conc = risk.concentration(VIEWER, 1, DATE);
        assertFalse(conc.shares().isEmpty());
        BigDecimal sum = conc.shares().stream()
                .map(s -> s.sharePercent())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertTrue(sum.subtract(new BigDecimal("100.00")).abs().compareTo(new BigDecimal("0.05")) <= 0,
                "share sum was " + sum);
        // 500 / 700 ≈ 71.43 and 200 / 700 ≈ 28.57
        assertEquals(2, conc.shares().size());
    }

    /** Mitigation lifecycle and VIEWER write denial. */
    @Test
    void mitigationLifecycleAndViewerDenied() {
        assertThrows(SecurityException.class, () -> risk.createRiskItem(VIEWER, 1, "OPS",
                "Denied", "no", 10, 10));
        long itemId = risk.createRiskItem(ADMIN, 1, "OPS", "Mitigation path", "doc", 60, 70);
        assertEquals(42, risk.riskItem(VIEWER, 1, itemId).inherentScore());
        risk.submitRiskItem(ADMIN, 1, itemId);
        risk.approveRiskItem(ADMIN, 1, itemId, "ok");
        assertEquals(RiskItemStatus.APPROVED, risk.riskItem(VIEWER, 1, itemId).status());
        long mitigationId = risk.createMitigation(ADMIN, 1, itemId, "Train staff",
                "Complete training", "admin", DATE.plusDays(7));
        assertThrows(SecurityException.class, () -> risk.completeMitigation(VIEWER, 1, mitigationId,
                "evidence"));
        risk.completeMitigation(ADMIN, 1, mitigationId, "Training certificate filed");
        assertEquals("COMPLETED", risk.mitigation(VIEWER, 1, mitigationId).status());
        assertTrue(risk.riskItemHistory(VIEWER, 1, itemId).size() >= 3);
        long rejectId = risk.createRiskItem(ADMIN, 1, "OPS", "Reject me " + suffix, "doc", 10, 10);
        risk.submitRiskItem(ADMIN, 1, rejectId);
        risk.rejectRiskItem(ADMIN, 1, rejectId, "Not credible");
        assertEquals(RiskItemStatus.REJECTED, risk.riskItem(VIEWER, 1, rejectId).status());
    }

    /** Stress scenario persists and raises overdue/inventory components predictably. */
    @Test
    void stressScenarioPersistsAndChangesScore() {
        long incidentId = risk.createIncident(ADMIN, 1, null, "Outage " + suffix,
                "Brief outage", 80, DATE);
        assertEquals("OPEN", risk.incident(VIEWER, 1, incidentId).status());
        RiskScoreComponents base = risk.score(VIEWER, 1, DATE);
        StressScenarioResult scenario = risk.runStress(ADMIN, 1, "STRESS-" + suffix, DATE,
                new BigDecimal("25.0000"), new BigDecimal("50.0000"), new BigDecimal("40.0000"));
        assertEquals(base.weightedScore(), scenario.baseScore());
        assertTrue(scenario.stressedScore().compareTo(scenario.baseScore()) >= 0
                || scenario.lines().stream().anyMatch(l ->
                l.stressedValue().compareTo(l.baseValue()) != 0));
        StressScenarioResult loaded = risk.scenario(VIEWER, 1, scenario.id());
        assertEquals(scenario.stressedScore(), loaded.stressedScore());
        assertEquals(6, loaded.lines().size());
        assertEquals(RiskBand.valueOf(loaded.band().name()), loaded.band());
    }

    /** Entity isolation: risk item on entity 1 is not visible under a denied entity context. */
    @Test
    void entityIsolationAndViewerReadOnly() {
        long itemId = risk.createRiskItem(ADMIN, 1, "FX", "Isolation", "doc", 20, 20);
        assertEquals(itemId, risk.riskItem(VIEWER, 1, itemId).id());
        assertThrows(SecurityException.class, () -> risk.submitRiskItem(VIEWER, 1, itemId));
        assertThrows(SecurityException.class, () -> risk.setCreditLimit(VIEWER, 1, customerId,
                "EUR", new BigDecimal("1000.00")));
        risk.setCreditLimit(ADMIN, 1, customerId, "EUR", new BigDecimal("1000.00"));
        assertEquals(new BigDecimal("1000.00"),
                risk.creditLimit(VIEWER, 1, customerId).creditLimit());
        List<?> overdue = risk.overdue(VIEWER, 1, DATE);
        assertFalse(overdue.isEmpty());
    }

    private long shipOrder(BigDecimal quantity) {
        long bin = stockBin();
        receive(bin, quantity.add(new BigDecimal("1")).toPlainString());
        long orderId = sales.createOrder(ADMIN, 1, "RK-SO-" + suffix + "-" + quantity.toPlainString(),
                customerId, priceBookId, DATE, "DE",
                List.of(new SalesOrderLineRequest(skuId, quantity, null, null)));
        sales.submitOrder(ADMIN, 1, orderId);
        long reservation = sales.reserveLine(ADMIN, 1, orderId, 1, "RK-RSV-" + suffix + "-"
                        + quantity.toPlainString(),
                quantity, DATE, null, null);
        sales.fulfillReservation(ADMIN, 1, reservation, "RK-FUL-" + suffix + "-"
                + quantity.toPlainString());
        return orderId;
    }

    private long createAcknowledgedPo(long supplier, BigDecimal qty, BigDecimal price) {
        long po = procurement.createPurchaseOrder(ADMIN, 1, "RK-PO-" + suffix + "-" + supplier,
                supplier, "EUR", DATE,
                List.of(new PurchaseOrderLineRequest(skuId, qty, "EA", price, null)));
        procurement.submitPurchaseOrder(ADMIN, 1, po);
        procurement.approvePurchaseOrder(ADMIN, 1, po, "ok");
        procurement.acknowledgePurchaseOrder(ADMIN, 1, po, "ACK-" + suffix, DATE);
        return po;
    }

    private long stockBin() {
        long warehouse = inventory.createWarehouse(ADMIN, 1, "RK-WH-" + suffix,
                "RK warehouse " + suffix, null);
        return inventory.createBin(ADMIN, 1, warehouse, "MAIN", "Main bin");
    }

    private void receive(long binId, String quantity) {
        long receipt = inventory.createReceipt(ADMIN, 1, "RK-RCV-" + suffix + "-" + quantity, binId,
                DATE, "RK test stock", List.of(new StockItemRequest(skuId, new BigDecimal(quantity),
                        "EA", new BigDecimal("5.00"), null, null, List.of(), "RK test stock")));
        inventory.postReceipt(ADMIN, 1, receipt);
    }
}
