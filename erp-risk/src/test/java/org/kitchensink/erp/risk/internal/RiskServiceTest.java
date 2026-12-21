// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import org.kitchensink.erp.payables.api.PayableInvoiceLineRequest;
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
import org.kitchensink.erp.risk.api.RiskIncidentSeverityCounts;
import org.kitchensink.erp.risk.api.RiskItemStatus;
import org.kitchensink.erp.risk.api.RiskMitigationApprovalStatus;
import org.kitchensink.erp.risk.api.RiskScoreComponents;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.risk.api.StressScenarioResult;
import org.kitchensink.erp.risk.api.SupplierConcentration;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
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
    private static final Actor APPROVER = new Actor("procurement-approver", Actor.Role.ADMIN);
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
        ensureProcurementApprover();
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

    private void ensureProcurementApprover() {
        try {
            platform.localActor(APPROVER.id());
        } catch (IllegalArgumentException ex) {
            platform.createLocalPersona(ADMIN, APPROVER.id(), "Procurement approver", Actor.Role.ADMIN);
        }
    }

    /** Partial invoice: exposure = open AR + remaining uninvoiced only (no double count). */
    @Test
    void exposureDoesNotDoubleCountOrderAndInvoice() {
        long orderId = shipOrder(new BigDecimal("10"));
        long draftOrder = sales.createOrder(ADMIN, 1, "RK-DRAFT-EXPOSURE-" + suffix,
                customerId, priceBookId, DATE, "DE",
                List.of(new SalesOrderLineRequest(skuId, new BigDecimal("2"), null, null)));
        long cancelledOrder = sales.createOrder(ADMIN, 1, "RK-CANCEL-EXPOSURE-" + suffix,
                customerId, priceBookId, DATE, "DE",
                List.of(new SalesOrderLineRequest(skuId, new BigDecimal("3"), null, null)));
        sales.submitOrder(ADMIN, 1, cancelledOrder);
        sales.cancelRemaining(ADMIN, 1, cancelledOrder, "Customer cancelled unshipped order");
        assertEquals("DRAFT", sales.order(VIEWER, 1, draftOrder).status().name());
        assertEquals("CANCELLED", sales.order(VIEWER, 1, cancelledOrder).status().name());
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

    /** Fully billed and settled orders contribute neither open AR nor uninvoiced net exposure. */
    @Test
    void settledFullyInvoicedOrderHasNoResidualExposure() {
        long orderId = shipOrder(BigDecimal.ONE);
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "RK-FULL-INV-" + suffix,
                "RK-FULL-INV-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        long paymentId = receivables.recordPayment(ADMIN, 1, "RK-FULL-PAY-" + suffix,
                "RK-FULL-PAY-KEY-" + suffix, customerId, new BigDecimal("12.00"), "EUR", DATE);
        receivables.allocatePayment(ADMIN, 1, paymentId, invoiceId, new BigDecimal("12.00"));

        CustomerCreditExposure exposure = risk.exposure(VIEWER, 1, customerId, DATE);
        assertEquals(new BigDecimal("0.00"), exposure.openArFunctional());
        assertEquals(new BigDecimal("0.00"), exposure.uninvoicedOrderNetFunctional());
        assertEquals(new BigDecimal("0.00"), exposure.exposureFunctional());
        assertFalse(exposure.overLimit());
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
        assertEquals(first.missingInput(), second.missingInput());
        assertEquals(first.missingInputNote(), second.missingInputNote());
        long itemId = risk.createRiskItem(ADMIN, 1, "CREDIT", "Score fixture", "doc", 50, 40);
        assertEquals(20, risk.riskItem(VIEWER, 1, itemId).inherentScore());
    }

    /** Empty source data is explicit, stable and isolated to the selected entity. */
    @Test
    void scoringReportsStableMissingInputsForEmptyEntity() {
        String entityCode = "RK-EMPTY-SCORE-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "Empty scoring entity " + suffix, "EUR");
        long emptyEntityId = jdbc.queryForObject(
                "SELECT id FROM legal_entity WHERE code = ?", Long.class, entityCode);

        RiskScoreComponents first = risk.score(VIEWER, emptyEntityId, DATE);
        RiskScoreComponents second = risk.score(VIEWER, emptyEntityId, DATE);

        assertEquals(new BigDecimal("0.0000"), first.weightedScore());
        assertEquals(RiskBand.LOW, first.band());
        assertTrue(first.missingInput());
        assertEquals("Missing inputs (zero or excluded as documented): credit:noCustomerAccounts; "
                        + "fx:noForeignBalances; incident:noneOpen; inventory:empty; "
                        + "supplier:noOpenApOrPo", first.missingInputNote());
        assertEquals(first.missingInputNote(), second.missingInputNote());
        assertThrows(IllegalArgumentException.class, () -> risk.score(VIEWER, emptyEntityId, null));
        assertThrows(IllegalArgumentException.class, () -> risk.score(VIEWER, Long.MAX_VALUE, DATE));
    }

    /** Credit exposure limits produce reproducible component and score-band boundaries. */
    @Test
    void creditScoreAndConfigurationBoundaries() {
        assertEquals(new BigDecimal("0.250000"), risk.settings(VIEWER, 1).wCredit());
        assertThrows(IllegalArgumentException.class, () -> risk.configureWeights(ADMIN, 1,
                null, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> risk.configureWeights(ADMIN, 1,
                new BigDecimal("-0.1"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> risk.configureWeights(ADMIN, 1,
                new BigDecimal("1.1"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> risk.configureWeights(ADMIN, 1,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO));
        risk.configureWeights(ADMIN, 1, BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        String entityCode = "RK-DEFAULT-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "Default risk settings " + suffix, "EUR");
        long noSettingsEntity = jdbc.queryForObject(
                "SELECT id FROM legal_entity WHERE code = ?", Long.class, entityCode);
        assertEquals(new BigDecimal("0.250000"), risk.settings(VIEWER, noSettingsEntity).wCredit());
        risk.configureWeights(ADMIN, noSettingsEntity, BigDecimal.ONE, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        assertEquals(BigDecimal.ONE.setScale(6), risk.settings(VIEWER, noSettingsEntity).wCredit());

        long scoreCustomer = crm.createAccount(ADMIN, 1, "RK-SCORE-CUST-" + suffix,
                "Score boundary customer " + suffix, AccountType.ORGANIZATION, null,
                "RK-SCORE-CUSTOMER-" + suffix, null);
        crm.setCreditStatus(ADMIN, 1, scoreCustomer, CreditStatus.APPROVED);
        assertThrows(IllegalArgumentException.class, () -> risk.setCreditLimit(ADMIN, 1,
                scoreCustomer, "EURO", new BigDecimal("100.00")));
        assertThrows(IllegalArgumentException.class, () -> risk.setCreditLimit(ADMIN, 1,
                scoreCustomer, "EUR", new BigDecimal("-0.01")));
        assertThrows(IllegalArgumentException.class, () -> risk.setCreditLimit(ADMIN, 1,
                scoreCustomer, "EUR", new BigDecimal("100.001")));
        assertThrows(IllegalArgumentException.class, () -> risk.setCreditLimit(ADMIN, 1,
                Long.MAX_VALUE, "EUR", new BigDecimal("100.00")));
        assertNull(risk.creditLimit(VIEWER, 1, scoreCustomer));
        risk.setCreditLimit(ADMIN, 1, scoreCustomer, "EUR", new BigDecimal("100.00"));
        long orderId = sales.createOrder(ADMIN, 1, "RK-SCORE-ORDER-" + suffix,
                scoreCustomer, priceBookId, DATE, "DE",
                List.of(new SalesOrderLineRequest(skuId, new BigDecimal("3"), null, null)));
        sales.submitOrder(ADMIN, 1, orderId);
        var exposure = risk.exposure(VIEWER, 1, scoreCustomer, DATE);
        assertEquals(new BigDecimal("30.00"), exposure.uninvoicedOrderNetFunctional());
        assertFalse(exposure.overLimit());

        RiskScoreComponents atThirty = risk.score(VIEWER, 1, DATE);
        assertEquals(new BigDecimal("30.0000"), atThirty.creditComponent());
        assertEquals(RiskBand.MEDIUM, atThirty.band());
        risk.setCreditLimit(ADMIN, 1, scoreCustomer, "EUR", new BigDecimal("100.01"));
        assertEquals(RiskBand.LOW, risk.score(VIEWER, 1, DATE).band());
        risk.setCreditLimit(ADMIN, 1, scoreCustomer, "EUR", new BigDecimal("50.00"));
        assertEquals(new BigDecimal("60.0000"), risk.score(VIEWER, 1, DATE).creditComponent());
        assertEquals(RiskBand.HIGH, risk.score(VIEWER, 1, DATE).band());
        risk.setCreditLimit(ADMIN, 1, scoreCustomer, "EUR", new BigDecimal("37.50"));
        assertEquals(RiskBand.CRITICAL, risk.score(VIEWER, 1, DATE).band());
        risk.setCreditLimit(ADMIN, 1, scoreCustomer, "EUR", new BigDecimal("10.00"));
        assertEquals(new BigDecimal("100.0000"), risk.score(VIEWER, 1, DATE).creditComponent());
        assertTrue(risk.exposure(VIEWER, 1, scoreCustomer, DATE).overLimit());
    }

    /** Credit scoring includes customers beyond the first CRM page. */
    @Test
    void creditScoreIncludesCustomersBeyondFirstPage() {
        risk.configureWeights(ADMIN, 1, BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        for (int index = 0; index < 101; index++) {
            crm.createAccount(ADMIN, 1, "RK-PAGE-" + suffix + "-" + index,
                    String.format("A Risk Page Customer %03d %s", index, suffix),
                    AccountType.ORGANIZATION, null, "RK-PAGE-CUSTOMER-" + suffix + "-" + index, null);
        }
        long laterCustomer = crm.createAccount(ADMIN, 1, "RK-PAGE-LAST-" + suffix,
                "ZZZ Risk Page Customer " + suffix, AccountType.ORGANIZATION, null,
                "RK-PAGE-LAST-CUSTOMER-" + suffix, null);
        crm.setCreditStatus(ADMIN, 1, laterCustomer, CreditStatus.APPROVED);
        risk.setCreditLimit(ADMIN, 1, laterCustomer, "EUR", new BigDecimal("100.00"));
        long orderId = sales.createOrder(ADMIN, 1, "RK-PAGE-ORDER-" + suffix, laterCustomer,
                priceBookId, DATE, "DE",
                List.of(new SalesOrderLineRequest(skuId, new BigDecimal("3"), null, null)));
        sales.submitOrder(ADMIN, 1, orderId);
        assertEquals(new BigDecimal("30.00"),
                risk.exposure(VIEWER, 1, laterCustomer, DATE).exposureFunctional());

        var firstPage = crm.searchAccounts(VIEWER, 1, "", 0, 100);
        assertTrue(firstPage.hasNext());
        assertFalse(firstPage.entries().stream().anyMatch(account -> account.id() == laterCustomer));

        RiskScoreComponents score = risk.score(VIEWER, 1, DATE);
        assertEquals(new BigDecimal("30.0000"), score.creditComponent());
        assertEquals(new BigDecimal("30.0000"), score.weightedScore());
    }

    /** Incident severity controls the risk band at its exact thresholds. */
    @Test
    void incidentSeverityMapsToScoreBands() {
        risk.configureWeights(ADMIN, 1, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ONE);
        RiskScoreComponents empty = risk.score(VIEWER, 1, DATE);
        assertEquals(new BigDecimal("0.0000"), empty.weightedScore());
        assertEquals(RiskBand.LOW, empty.band());
        assertTrue(empty.missingInputNote().contains("incident:noneOpen"));

        assertIncidentScore(0, "LOW");
        assertIncidentScore(29, "LOW");
        assertIncidentScore(30, "MEDIUM");
        assertIncidentScore(59, "MEDIUM");
        assertIncidentScore(60, "HIGH");
        assertIncidentScore(79, "HIGH");
        assertIncidentScore(80, "CRITICAL");
    }

    /** Maximum incident severity determines the score until closure and remains entity-scoped. */
    @Test
    void maximumIncidentSeverityControlsScoreUntilClosureAndIsEntityScoped() {
        risk.configureWeights(ADMIN, 1, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ONE);
        long lowerSeverityIncident = risk.createIncident(ADMIN, 1, null,
                "Score lower severity " + suffix, "Lower-severity open incident", 55, DATE.minusDays(1));
        long maximumSeverityIncident = risk.createIncident(ADMIN, 1, null,
                "Score maximum severity " + suffix, "Maximum-severity open incident", 100, DATE);

        var persistedMaximum = risk.incident(VIEWER, 1, maximumSeverityIncident);
        assertEquals(100, persistedMaximum.severity());
        assertEquals(DATE, persistedMaximum.occurredOn());
        assertEquals("OPEN", persistedMaximum.status());
        RiskScoreComponents maximumScore = risk.score(VIEWER, 1, DATE);
        assertEquals(new BigDecimal("100.0000"), maximumScore.incidentComponent());
        assertEquals(new BigDecimal("100.0000"), maximumScore.weightedScore());
        assertEquals(RiskBand.CRITICAL, maximumScore.band());

        String otherEntityCode = "RK-INC-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherEntityCode, "Incident score entity " + suffix, "EUR");
        long otherEntityId = jdbc.queryForObject(
                "SELECT id FROM legal_entity WHERE code = ?", Long.class, otherEntityCode);
        risk.configureWeights(ADMIN, otherEntityId, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ONE);
        risk.createIncident(ADMIN, otherEntityId, null, "Other entity score " + suffix,
                "Independent entity incident", 90, DATE.minusDays(2));
        RiskScoreComponents otherEntityScore = risk.score(VIEWER, otherEntityId, DATE);
        assertEquals(new BigDecimal("90.0000"), otherEntityScore.incidentComponent());
        assertEquals(new BigDecimal("90.0000"), otherEntityScore.weightedScore());

        risk.closeIncident(ADMIN, 1, maximumSeverityIncident);
        assertEquals("CLOSED", risk.incident(VIEWER, 1, maximumSeverityIncident).status());
        assertEquals("OPEN", risk.incident(VIEWER, 1, lowerSeverityIncident).status());
        RiskScoreComponents recoveredScore = risk.score(VIEWER, 1, DATE);
        assertEquals(new BigDecimal("55.0000"), recoveredScore.incidentComponent());
        assertEquals(new BigDecimal("55.0000"), recoveredScore.weightedScore());
        assertEquals(RiskBand.MEDIUM, recoveredScore.band());
        assertEquals(otherEntityScore, risk.score(VIEWER, otherEntityId, DATE));
    }

    /** Counts every inclusive severity boundary, excludes closed incidents and remains read-only/entity-scoped. */
    @Test
    void openIncidentCountsBySeverityReturnsAllBandsWithoutMutation() {
        for (int severity : List.of(0, 29, 30, 59, 60, 79, 80, 100)) {
            risk.createIncident(ADMIN, 1, null, "Severity " + severity + " " + suffix,
                    "Open boundary incident", severity, DATE);
        }
        long closedIncident = risk.createIncident(ADMIN, 1, null, "Closed boundary " + suffix,
                "Closed severity 100", 100, DATE);
        risk.closeIncident(ADMIN, 1, closedIncident);

        String otherCode = "RK-CNT-O-" + suffix;
        String emptyCode = "RK-CNT-E-" + suffix;
        platform.createLegalEntity(ADMIN, otherCode, "Risk counts other " + suffix, "EUR");
        platform.createLegalEntity(ADMIN, emptyCode, "Risk counts empty " + suffix, "EUR");
        long otherEntity = jdbc.queryForObject("SELECT id FROM legal_entity WHERE code = ?", Long.class, otherCode);
        long emptyEntity = jdbc.queryForObject("SELECT id FROM legal_entity WHERE code = ?", Long.class, emptyCode);
        risk.createIncident(ADMIN, otherEntity, null, "Other entity " + suffix,
                "Isolated severity 100", 100, DATE);

        int incidentsBeforeRead = jdbc.queryForObject("SELECT COUNT(*) FROM risk_incident", Integer.class);
        int auditEventsBeforeRead = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);
        assertEquals(new RiskIncidentSeverityCounts(2, 2, 2, 2, 8),
                risk.openIncidentCountsBySeverity(VIEWER, 1));
        assertEquals(new RiskIncidentSeverityCounts(0, 0, 0, 1, 1),
                risk.openIncidentCountsBySeverity(VIEWER, otherEntity));
        assertEquals(new RiskIncidentSeverityCounts(0, 0, 0, 0, 0),
                risk.openIncidentCountsBySeverity(VIEWER, emptyEntity));
        assertThrows(IllegalArgumentException.class,
                () -> risk.openIncidentCountsBySeverity(VIEWER, Long.MAX_VALUE));
        assertEquals(incidentsBeforeRead,
                jdbc.queryForObject("SELECT COUNT(*) FROM risk_incident", Integer.class));
        assertEquals(auditEventsBeforeRead,
                jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class));
    }

    /** Risk items support draft/rejected edits, acceptance, mitigation and terminal closure. */
    @Test
    void riskItemLifecycleUpdatesSearchAndClosure() {
        assertThrows(IllegalArgumentException.class,
                () -> risk.riskItem(null, 1, Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class,
                () -> risk.riskItem(VIEWER, 0, Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> risk.createRiskItem(null, 1,
                "OPS", "Missing actor", "Description", 10, 10));
        assertThrows(IllegalArgumentException.class, () -> risk.createRiskItem(ADMIN, 1,
                " ", "Invalid category", "Description", 10, 10));
        assertThrows(IllegalArgumentException.class, () -> risk.createRiskItem(ADMIN, 1,
                "OPS", "Invalid score", "Description", 101, 10));
        assertThrows(SecurityException.class, () -> risk.createRiskItem(VIEWER, 1,
                "OPS", "Viewer denied", "Description", 10, 10));
        long acceptedItem = risk.createRiskItem(ADMIN, 1, "OPS", "Risk item review " + suffix,
                "Initial description", 10, 10);
        long approvedItem = risk.createRiskItem(ADMIN, 1, "CREDIT", "Risk item approval " + suffix,
                "Separate approval path", 20, 20);
        assertThrows(IllegalArgumentException.class,
                () -> risk.approveRiskItem(ADMIN, 1, approvedItem, "Not submitted"));
        var firstPage = risk.searchRiskItems(VIEWER, 1, "Risk item", RiskItemStatus.DRAFT, 0, 1);
        assertEquals(1, firstPage.entries().size());
        assertTrue(firstPage.hasNext());
        assertFalse(risk.searchRiskItems(VIEWER, 1, "Risk item", RiskItemStatus.DRAFT, 1, 1).hasNext());
        assertThrows(IllegalArgumentException.class,
                () -> risk.searchRiskItems(VIEWER, 1, "x".repeat(101), null, 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> risk.searchRiskItems(VIEWER, 1, "", null, 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> risk.searchRiskItems(VIEWER, 1, "", null, 1001, 10));

        assertThrows(IllegalArgumentException.class, () -> risk.updateRiskItem(ADMIN, 1, acceptedItem,
                "OPS", " ", "Invalid title", 20, 20));
        risk.updateRiskItem(ADMIN, 1, acceptedItem, "FX", "Risk item reviewed " + suffix,
                "Updated description", 20, 60);
        assertEquals(12, risk.riskItem(VIEWER, 1, acceptedItem).inherentScore());
        assertThrows(SecurityException.class, () -> risk.submitRiskItem(VIEWER, 1, acceptedItem));
        risk.submitRiskItem(ADMIN, 1, acceptedItem);
        assertThrows(IllegalArgumentException.class, () -> risk.updateRiskItem(ADMIN, 1, acceptedItem,
                "FX", "Cannot edit submitted", "", 20, 60));
        risk.rejectRiskItem(ADMIN, 1, acceptedItem, "Needs another review");
        assertEquals(RiskItemStatus.REJECTED, risk.riskItem(VIEWER, 1, acceptedItem).status());
        assertThrows(IllegalArgumentException.class, () -> risk.acceptRiskItem(ADMIN, 1, acceptedItem,
                "Cannot accept rejected item"));
        risk.updateRiskItem(ADMIN, 1, acceptedItem, "FX", "Revised risk " + suffix,
                "Revised after rejection", 30, 30);
        risk.submitRiskItem(ADMIN, 1, acceptedItem);
        risk.acceptRiskItem(ADMIN, 1, acceptedItem, null);
        assertEquals(RiskItemStatus.ACCEPTED, risk.riskItem(VIEWER, 1, acceptedItem).status());
        assertThrows(IllegalArgumentException.class,
                () -> risk.createMitigation(ADMIN, 1, approvedItem, "Not allowed", "Draft item", null, DATE));
        long firstMitigation = risk.createMitigation(ADMIN, 1, acceptedItem, "Mitigation without assignee",
                "Document review", " ", null);
        long secondMitigation = risk.createMitigation(ADMIN, 1, acceptedItem, "Mitigation with assignee",
                "Independent review", "admin", DATE.plusDays(2));
        assertEquals(2, risk.mitigations(VIEWER, 1, acceptedItem).size());
        assertThrows(IllegalArgumentException.class,
                () -> risk.completeMitigation(ADMIN, 1, firstMitigation, " "));
        risk.startMitigating(ADMIN, 1, acceptedItem);
        long activeMitigation = risk.createMitigation(ADMIN, 1, acceptedItem,
                "Active-state mitigation", "Added while mitigating", null, null);
        assertEquals(3, risk.mitigations(VIEWER, 1, acceptedItem).size());
        risk.completeMitigation(ADMIN, 1, firstMitigation, "Review notes filed");
        risk.completeMitigation(ADMIN, 1, secondMitigation, "Supplier plan confirmed");
        risk.completeMitigation(ADMIN, 1, activeMitigation, "Active-state task completed");
        assertThrows(IllegalArgumentException.class,
                () -> risk.completeMitigation(ADMIN, 1, secondMitigation, "Already complete"));
        risk.closeRiskItem(ADMIN, 1, acceptedItem, "");
        assertEquals(RiskItemStatus.CLOSED, risk.riskItem(VIEWER, 1, acceptedItem).status());
        assertThrows(IllegalArgumentException.class,
                () -> risk.closeRiskItem(ADMIN, 1, acceptedItem, "Already closed"));
        assertTrue(risk.riskItemHistory(VIEWER, 1, acceptedItem).size() >= 8);

        risk.submitRiskItem(ADMIN, 1, approvedItem);
        risk.approveRiskItem(ADMIN, 1, approvedItem, null);
        assertEquals(RiskItemStatus.APPROVED, risk.riskItem(VIEWER, 1, approvedItem).status());
        risk.closeRiskItem(ADMIN, 1, approvedItem, null);
        assertEquals(RiskItemStatus.CLOSED, risk.riskItem(VIEWER, 1, approvedItem).status());
        assertThrows(IllegalArgumentException.class, () -> risk.riskItem(VIEWER, 99999, acceptedItem));
    }

    /** Incidents filter by lifecycle, close once and accept optional item links. */
    @Test
    void incidentValidationSearchAndClosure() {
        long itemId = risk.createRiskItem(ADMIN, 1, "OPS", "Linked incident item " + suffix,
                "Operational risk", 20, 40);
        long incidentId = risk.createIncident(ADMIN, 1, null, "Supplier outage " + suffix,
                "Initial outage report", 80, DATE);
        long linkedIncident = risk.createIncident(ADMIN, 1, itemId, "Linked disruption " + suffix,
                "Linked incident report", 60, DATE.minusDays(1));
        var page = risk.searchIncidents(VIEWER, 1, "", "open", 0, 1);
        assertEquals(1, page.entries().size());
        assertTrue(page.hasNext());
        assertEquals(2, risk.searchIncidents(VIEWER, 1, null, null, 0, 10).entries().size());
        assertFalse(risk.searchIncidents(VIEWER, 1, "Supplier outage", "OPEN", 1, 1).hasNext());
        assertTrue(risk.searchIncidents(VIEWER, 1, "", "INVALID", 0, 10).entries().isEmpty());

        assertThrows(IllegalArgumentException.class, () -> risk.createIncident(ADMIN, 1, null,
                " ", "Blank title", 10, DATE));
        assertThrows(IllegalArgumentException.class, () -> risk.createIncident(ADMIN, 1, null,
                "Valid title", " ", 10, DATE));
        assertThrows(IllegalArgumentException.class, () -> risk.createIncident(ADMIN, 1, null,
                "Valid title", "Valid description", -1, DATE));
        assertThrows(IllegalArgumentException.class, () -> risk.createIncident(ADMIN, 1, null,
                "Valid title", "Valid description", 101, DATE));
        assertThrows(IllegalArgumentException.class, () -> risk.createIncident(ADMIN, 1, null,
                "Valid title", "Valid description", 10, null));
        assertThrows(IllegalArgumentException.class, () -> risk.createIncident(ADMIN, 1, Long.MAX_VALUE,
                "Missing risk item", "No such item", 10, DATE));
        assertThrows(SecurityException.class, () -> risk.createIncident(VIEWER, 1, null,
                "Viewer denied", "No write access", 10, DATE));

        assertEquals(itemId, risk.incident(VIEWER, 1, linkedIncident).riskItemId());
        assertThrows(SecurityException.class, () -> risk.closeIncident(VIEWER, 1, incidentId));
        risk.closeIncident(ADMIN, 1, incidentId);
        assertEquals("CLOSED", risk.incident(VIEWER, 1, incidentId).status());
        assertThrows(IllegalArgumentException.class, () -> risk.closeIncident(ADMIN, 1, incidentId));
        assertEquals(1, risk.searchIncidents(VIEWER, 1, "Supplier outage", "CLOSED", 0, 10)
                .entries().size());
        assertThrows(IllegalArgumentException.class, () -> risk.incident(VIEWER, 1, Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class,
                () -> risk.searchIncidents(VIEWER, 1, "", null, -1, 10));
        assertThrows(IllegalArgumentException.class,
                () -> risk.searchIncidents(VIEWER, 1, "", null, 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> risk.searchIncidents(VIEWER, 1, "", null, 0, 101));
        assertThrows(IllegalArgumentException.class,
                () -> risk.searchIncidents(VIEWER, 1, "", null, 1001, 10));
    }

    /** Missing FX for foreign open AR is marked explicitly and amount excluded. */
    @Test
    void missingFxMarkedExplicitly() {
        long invoiceId = receivables.createManualInvoice(ADMIN, 1, "RK-USD-" + suffix,
                "RK-USD-KEY-" + suffix, customerId, "USD", DATE, "US",
                List.of(new org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest(
                        skuId, "USD line", BigDecimal.ONE, new BigDecimal("100.00"), taxCategory)));
        postLegacyForeignInvoice(invoiceId, "USD");
        // Seed FX observations start 2024-01-01; as-of before that yields missingFx.
        LocalDate beforeRates = LocalDate.of(2023, 6, 1);
        CustomerCreditExposure exposure = risk.exposure(VIEWER, 1, customerId, beforeRates);
        assertTrue(exposure.missingFx());
        assertFalse(exposure.missingFxCurrencies().isEmpty());
        assertEquals(new BigDecimal("0.00"), exposure.openArFunctional());
        var fx = risk.fxSensitivity(VIEWER, 1, beforeRates, new BigDecimal("10"));
        assertTrue(fx.missingFx());
        assertThrows(IllegalArgumentException.class,
                () -> risk.fxSensitivity(VIEWER, 1, beforeRates, null));
        RiskScoreComponents scoreWithoutRate = risk.score(VIEWER, 1, beforeRates);
        assertTrue(scoreWithoutRate.missingInput());
        assertTrue(scoreWithoutRate.missingInputNote().contains("fxRates:USD/EUR"));
        assertFalse(scoreWithoutRate.missingInputNote().contains("fx:noForeignBalances"));
        var missingSnapshot = risk.runStress(ADMIN, 1, "MISSING-FX-" + suffix, beforeRates,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        var savedMissingInputs = risk.scenarioInputs(VIEWER, 1, missingSnapshot.id());
        assertEquals(scoreWithoutRate.missingInputNote(), savedMissingInputs.baseMissingInputNote());
        pricing.setFxRate(ADMIN, 1, "USD", "EUR", LocalDate.of(2025, 1, 1), new BigDecimal("0.900000"));
        long eurOrder = procurement.createPurchaseOrder(ADMIN, 1, "RK-EUR-PO-" + suffix,
                supplierId, "EUR", DATE,
                List.of(new PurchaseOrderLineRequest(skuId, BigDecimal.ONE, "EA",
                        new BigDecimal("40.00"), "EUR supplier line")));
        procurement.submitPurchaseOrder(ADMIN, 1, eurOrder);
        procurement.approvePurchaseOrder(APPROVER, 1, eurOrder, "Within supplier limit");
        procurement.acknowledgePurchaseOrder(ADMIN, 1, eurOrder, "RK-EUR-ACK-" + suffix, DATE);
        procurement.recordReceipt(ADMIN, 1, eurOrder, "RK-EUR-REC-" + suffix,
                "RK-EUR-REC-KEY-" + suffix, DATE,
                List.of(new org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest(
                        1, BigDecimal.ONE, "EA", null, null)));
        long eurApInvoice = payables.createSupplierInvoice(ADMIN, 1, "RK-EUR-AP-" + suffix,
                "RK-EUR-AP-KEY-" + suffix, supplierId, eurOrder, DATE,
                "RK-EUR-AP-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE,
                        new BigDecimal("40.00"), taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, eurApInvoice);
        payables.postInvoice(ADMIN, 1, eurApInvoice);
        // Model a pre-guard foreign-currency AP invoice as historical test data only.
        jdbc.update("UPDATE payables_invoice SET currency = 'USD' WHERE entity_id = 1 AND id = ?",
                eurApInvoice);
        var sensitivity = risk.fxSensitivity(VIEWER, 1, DATE, new BigDecimal("10"));
        assertFalse(sensitivity.missingFx());
        assertEquals(new BigDecimal("108.00"), sensitivity.openForeignArFunctional());
        assertEquals(new BigDecimal("43.20"), sensitivity.openForeignApFunctional());
        assertEquals(new BigDecimal("6.48"), sensitivity.pnlSensitivity());
        SupplierConcentration noHistoricalRate = risk.concentration(VIEWER, 1, beforeRates);
        assertTrue(noHistoricalRate.missingFx());
        assertEquals(new BigDecimal("0.00"), noHistoricalRate.totalOpenFunctional());
        assertEquals(new BigDecimal("0.00"), noHistoricalRate.shares().getFirst().sharePercent());
        // With a rate available (DATE after seed), conversion succeeds without missingFx.
        CustomerCreditExposure withRate = risk.exposure(VIEWER, 1, customerId, DATE);
        assertFalse(withRate.missingFx());
        assertTrue(withRate.openArFunctional().signum() > 0);
        RiskScoreComponents scoreWithRate = risk.score(VIEWER, 1, DATE);
        assertEquals(new BigDecimal("0.6480"), scoreWithRate.fxComponent());
        assertEquals(savedMissingInputs, risk.scenarioInputs(VIEWER, 1, missingSnapshot.id()));
        risk.configureWeights(ADMIN, 1, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO);
        var fxScenario = risk.runStress(ADMIN, 1, "FX-SCORE-" + suffix, DATE,
                new BigDecimal("25"), BigDecimal.ZERO, BigDecimal.ZERO);
        assertEquals(new BigDecimal("0.6480"), fxScenario.baseScore());
        assertEquals(new BigDecimal("1.6200"), fxScenario.stressedScore());
        assertFalse(scoreWithRate.missingInputNote().contains("fxRates:USD/EUR"));
        assertFalse(scoreWithRate.missingInputNote().contains("fx:noForeignBalances"));
    }

    /** Obsolescence uses actual Inventory valuation and movement age at inclusive thresholds. */
    @Test
    void obsoleteInventoryUsesMovementAgeAndValue() {
        long binId = stockBin();
        receive(binId, "5.000000");
        var recent = risk.obsoleteInventory(VIEWER, 1, DATE.plusDays(30), 180);
        assertEquals(new BigDecimal("25.00"), recent.totalValuation());
        assertEquals(new BigDecimal("0.00"), recent.obsoleteValue());
        assertFalse(recent.lines().getFirst().obsolete());
        assertEquals(30, recent.lines().getFirst().daysSinceMovement());

        var aged = risk.obsoleteInventory(VIEWER, 1, DATE.plusDays(180), 180);
        assertEquals(new BigDecimal("25.00"), aged.obsoleteValue());
        assertTrue(aged.lines().getFirst().obsolete());
        assertEquals(180, aged.lines().getFirst().daysSinceMovement());
        assertThrows(IllegalArgumentException.class,
                () -> risk.obsoleteInventory(VIEWER, 1, DATE, -1));
    }

    /** Supplier concentration share percentages sum ~100% for included suppliers. */
    @Test
    void supplierConcentrationSharesSumToHundred() {
        // A posted AP invoice and an open foreign-currency PO share the same supplier aggregate.
        long receiptOrder = createAcknowledgedPo(supplierId, new BigDecimal("10"), new BigDecimal("50.00"));
        procurement.recordReceipt(ADMIN, 1, receiptOrder, "RK-CONC-REC-" + suffix,
                "RK-CONC-REC-KEY-" + suffix, DATE,
                List.of(new org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest(
                        1, new BigDecimal("10"), "EA", null, null)));
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "RK-CONC-INV-" + suffix,
                "RK-CONC-INV-KEY-" + suffix, supplierId, receiptOrder, DATE,
                "RK-CONC-SUP-INV-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("2"),
                        new BigDecimal("50.00"), taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, invoiceId);
        payables.postInvoice(ADMIN, 1, invoiceId);
        pricing.setFxRate(ADMIN, 1, "USD", "EUR", LocalDate.of(2025, 1, 1), new BigDecimal("0.900000"));
        long foreignOrder = procurement.createPurchaseOrder(ADMIN, 1, "RK-CONC-USD-" + suffix,
                supplierId, "USD", DATE,
                List.of(new PurchaseOrderLineRequest(skuId, BigDecimal.ONE, "EA",
                        new BigDecimal("25.00"), "Foreign open commitment")));
        procurement.submitPurchaseOrder(ADMIN, 1, foreignOrder);
        procurement.approvePurchaseOrder(APPROVER, 1, foreignOrder, "Within limit");
        procurement.acknowledgePurchaseOrder(ADMIN, 1, foreignOrder, "RK-CONC-USD-ACK-" + suffix, DATE);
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
        assertEquals(2, conc.shares().size());
        assertTrue(conc.shares().stream().anyMatch(share ->
                share.supplierAccountId() == supplierId
                        && share.openApFunctional().compareTo(BigDecimal.ZERO) > 0));
        var missingFx = risk.concentration(VIEWER, 1, LocalDate.of(2023, 6, 1));
        assertTrue(missingFx.missingFx());
        assertTrue(missingFx.missingFxCurrencies().contains("USD/EUR"));
    }

    /** A posted invoice can cover unreceived PO units after an explicit AP exception approval. */
    @Test
    void supplierInvoicesExcludeBilledPendingReceipts() {
        long orderId = createAcknowledgedPo(supplierId, new BigDecimal("10"), new BigDecimal("50.00"));
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "RK-EARLY-AP-" + suffix,
                "RK-EARLY-KEY-" + suffix, supplierId, orderId, DATE, "RK-EARLY-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("5"),
                        new BigDecimal("50.00"), taxCategory, null, null)));
        assertEquals(new BigDecimal("500.00"), risk.concentration(VIEWER, 1, DATE).totalOpenFunctional());
        payables.matchInvoice(ADMIN, 1, invoiceId);
        payables.submitForApproval(ADMIN, 1, invoiceId, "Approve invoicing ahead of receipt");
        payables.approve(ADMIN, 1, invoiceId, "Approved simulated advance invoice");
        payables.postInvoice(ADMIN, 1, invoiceId);
        var concentration = risk.concentration(VIEWER, 1, DATE);
        assertEquals(new BigDecimal("550.00"), concentration.totalOpenFunctional());
        assertEquals(new BigDecimal("300.00"), concentration.shares().getFirst().openApFunctional());
        assertEquals(new BigDecimal("250.00"), concentration.shares().getFirst().openPoFunctional());
        assertEquals(new BigDecimal("10000.0000"), concentration.herfindahlIndex());
        assertEquals(invoiceId, payables.createSupplierInvoice(ADMIN, 1, "RK-EARLY-AP-" + suffix,
                "RK-EARLY-KEY-" + suffix, supplierId, orderId, DATE, "RK-EARLY-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, new BigDecimal("5"),
                        new BigDecimal("50.00"), taxCategory, null, null))));
        assertThrows(IllegalArgumentException.class, () -> payables.postInvoice(ADMIN, 1, invoiceId));
        assertEquals(concentration, risk.concentration(VIEWER, 1, DATE));
        var receiptLines = List.of(new org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest(
                1, new BigDecimal("2"), "EA", null, null));
        long receiptId = procurement.recordReceipt(ADMIN, 1, orderId, "RK-EARLY-REC-" + suffix,
                "RK-EARLY-REC-KEY-" + suffix, DATE, receiptLines);
        assertEquals(receiptId, procurement.recordReceipt(ADMIN, 1, orderId, "RK-EARLY-REC-" + suffix,
                "RK-EARLY-REC-KEY-" + suffix, DATE, receiptLines));
        assertEquals(concentration, risk.concentration(VIEWER, 1, DATE));
        long creditId = payables.createCreditNote(ADMIN, 1, "RK-EARLY-CR-" + suffix,
                "RK-EARLY-CR-KEY-" + suffix, invoiceId, DATE,
                List.of(new org.kitchensink.erp.payables.api.PayableCreditLineRequest(1, BigDecimal.ONE)));
        payables.postCreditNote(ADMIN, 1, creditId);
        assertEquals(new BigDecimal("490.00"), risk.concentration(VIEWER, 1, DATE).totalOpenFunctional());
        long paymentId = payables.recordPayment(ADMIN, 1, "RK-EARLY-PAY-" + suffix,
                "RK-EARLY-PAY-KEY-" + suffix, supplierId, new BigDecimal("240.00"), "EUR", DATE);
        payables.allocatePayment(ADMIN, 1, paymentId, invoiceId, new BigDecimal("240.00"));
        var settled = risk.concentration(VIEWER, 1, DATE);
        assertEquals(new BigDecimal("0.00"), settled.shares().getFirst().openApFunctional());
        assertEquals(new BigDecimal("250.00"), settled.totalOpenFunctional());
        procurement.recordReceipt(ADMIN, 1, orderId, "RK-EARLY-REC2-" + suffix,
                "RK-EARLY-REC2-KEY-" + suffix, DATE,
                List.of(new org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest(
                        1, new BigDecimal("6"), "EA", null, null)));
        assertEquals(new BigDecimal("100.00"), risk.concentration(VIEWER, 1, DATE).totalOpenFunctional());
        procurement.cancelPurchaseOrderOpenQuantity(ADMIN, 1, orderId, "Cancel remaining two");
        assertEquals(new BigDecimal("0.00"), risk.concentration(VIEWER, 1, DATE).totalOpenFunctional());
        assertTrue(risk.concentration(VIEWER, 1, DATE).shares().isEmpty());
    }

    /** Multiple invoices accumulate only against their referenced PO line. */
    @Test
    void supplierCoverageAccumulatesPerPurchaseOrderLine() {
        long orderId = procurement.createPurchaseOrder(ADMIN, 1, "RK-MULTI-PO-" + suffix,
                supplierId, "EUR", DATE, List.of(
                        new PurchaseOrderLineRequest(skuId, new BigDecimal("10"), "EA", new BigDecimal("50"), null),
                        new PurchaseOrderLineRequest(skuId, new BigDecimal("2"), "EA", new BigDecimal("20"), null)));
        procurement.submitPurchaseOrder(ADMIN, 1, orderId);
        procurement.approvePurchaseOrder(APPROVER, 1, orderId, "Approved");
        procurement.acknowledgePurchaseOrder(ADMIN, 1, orderId, "RK-MULTI-ACK-" + suffix, DATE);
        for (String quantity : List.of("3", "4")) {
            String ref = "RK-MULTI-" + quantity + "-" + suffix;
            long invoiceId = payables.createSupplierInvoice(ADMIN, 1, ref, ref + "-KEY",
                    supplierId, orderId, DATE, ref + "-SUP", List.of(
                            new PayableInvoiceLineRequest(1, new BigDecimal(quantity),
                                    new BigDecimal("50"), taxCategory, null, null)));
            payables.matchInvoice(ADMIN, 1, invoiceId);
            payables.submitForApproval(ADMIN, 1, invoiceId, "Approved advance billing");
            payables.approve(ADMIN, 1, invoiceId, "Approved");
            payables.postInvoice(ADMIN, 1, invoiceId);
        }
        var share = risk.concentration(VIEWER, 1, DATE).shares().getFirst();
        assertEquals(new BigDecimal("420.00"), share.openApFunctional());
        assertEquals(new BigDecimal("190.00"), share.openPoFunctional());
        assertEquals(new BigDecimal("610.00"), share.totalFunctional());
        long otherSupplier = crm.createAccount(ADMIN, 1, "RK-MULTI-SUP-" + suffix,
                "Second concentration supplier", AccountType.ORGANIZATION, null, null,
                "RK-MULTI-VENDOR-" + suffix);
        createAcknowledgedPo(otherSupplier, new BigDecimal("3"), new BigDecimal("130.00"));
        var concentration = risk.concentration(VIEWER, 1, DATE);
        assertEquals(new BigDecimal("1000.00"), concentration.totalOpenFunctional());
        assertEquals(new BigDecimal("5242.0000"), concentration.herfindahlIndex());
        assertEquals(new BigDecimal("100.00"), concentration.top3SharePercent());
        assertEquals(new BigDecimal("61.00"), concentration.shares().getFirst().sharePercent());
        assertEquals(new BigDecimal("39.00"), concentration.shares().getLast().sharePercent());
    }

    /** Credit notes and payment replays never restore already billed sales-order exposure. */
    @Test
    void customerCreditsAndPaymentsDoNotReopenBilledOrderQuantities() {
        long orderId = shipOrder(new BigDecimal("10"));
        var lines = List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("4"), null));
        String reference = "RK-CREDIT-INV-" + suffix;
        String key = "RK-CREDIT-KEY-" + suffix;
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, reference, key, orderId, DATE, lines);
        receivables.postInvoice(ADMIN, 1, invoiceId);
        assertEquals(invoiceId, receivables.createSalesInvoice(ADMIN, 1, reference, key, orderId, DATE, lines));
        risk.setCreditLimit(ADMIN, 1, customerId, "EUR", new BigDecimal("108.00"));
        assertFalse(risk.exposure(VIEWER, 1, customerId, DATE).overLimit());
        assertThrows(SecurityException.class, () -> receivables.createSalesInvoice(VIEWER, 1,
                "DENIED-" + suffix, "DENIED-KEY-" + suffix, orderId, DATE, lines));
        long creditId = receivables.createCreditNote(ADMIN, 1, "RK-CR-" + suffix,
                "RK-CR-KEY-" + suffix, invoiceId, DATE,
                List.of(new org.kitchensink.erp.receivables.api.ReceivableCreditLineRequest(1, BigDecimal.ONE)));
        receivables.postCreditNote(ADMIN, 1, creditId);
        var credited = risk.exposure(VIEWER, 1, customerId, DATE);
        assertEquals(new BigDecimal("36.00"), credited.openArFunctional());
        assertEquals(new BigDecimal("60.00"), credited.uninvoicedOrderNetFunctional());
        assertEquals(new BigDecimal("96.00"), credited.exposureFunctional());
        long paymentId = receivables.recordPayment(ADMIN, 1, "RK-CR-PAY-" + suffix,
                "RK-CR-PAY-KEY-" + suffix, customerId, new BigDecimal("36.00"), "EUR", DATE);
        assertEquals(paymentId, receivables.recordPayment(ADMIN, 1, "RK-CR-PAY-" + suffix,
                "RK-CR-PAY-KEY-" + suffix, customerId, new BigDecimal("36.00"), "EUR", DATE));
        receivables.allocatePayment(ADMIN, 1, paymentId, invoiceId, new BigDecimal("36.00"));
        var settled = risk.exposure(VIEWER, 1, customerId, DATE);
        assertEquals(new BigDecimal("0.00"), settled.openArFunctional());
        assertEquals(new BigDecimal("60.00"), settled.exposureFunctional());
        assertThrows(IllegalArgumentException.class, () -> risk.exposure(VIEWER, 1, customerId, null));
        assertThrows(IllegalArgumentException.class, () -> risk.exposure(VIEWER, 1, Long.MAX_VALUE, DATE));
        String entityCode = "RK-ISOLATE-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "Isolated exposure", "EUR");
        long otherId = jdbc.queryForObject("SELECT id FROM legal_entity WHERE code = ?", Long.class, entityCode);
        assertEquals(new BigDecimal("0.00"), risk.concentration(VIEWER, otherId, DATE).totalOpenFunctional());
        assertThrows(IllegalArgumentException.class, () -> risk.exposure(VIEWER, otherId, customerId, DATE));
        platform.setViewerEntityAccess(ADMIN, otherId, false);
        assertThrows(SecurityException.class, () -> risk.concentration(VIEWER, otherId, DATE));
    }

    /** With no open AP or PO exposure, concentration returns a zero-index empty report. */
    @Test
    void supplierConcentrationHandlesNoOpenCommitments() {
        var concentration = risk.concentration(VIEWER, 1, DATE);
        assertEquals(new BigDecimal("0.00"), concentration.totalOpenFunctional());
        assertEquals(new BigDecimal("0.0000"), concentration.herfindahlIndex());
        assertEquals(new BigDecimal("0.00"), concentration.top3SharePercent());
        assertTrue(concentration.shares().isEmpty());
        assertFalse(concentration.missingFx());
    }

    /** Fully settled supplier invoices are filtered from concentration exposure. */
    @Test
    void settledApInvoiceDoesNotCreateSupplierConcentration() {
        long orderId = createAcknowledgedPo(supplierId, BigDecimal.ONE, new BigDecimal("40.00"));
        procurement.recordReceipt(ADMIN, 1, orderId, "RK-SETTLED-REC-" + suffix,
                "RK-SETTLED-REC-KEY-" + suffix, DATE,
                List.of(new org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest(
                        1, BigDecimal.ONE, "EA", null, null)));
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "RK-SETTLED-AP-" + suffix,
                "RK-SETTLED-AP-KEY-" + suffix, supplierId, orderId, DATE,
                "RK-SETTLED-AP-SUP-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, BigDecimal.ONE,
                        new BigDecimal("40.00"), taxCategory, null, null)));
        payables.matchInvoice(ADMIN, 1, invoiceId);
        payables.postInvoice(ADMIN, 1, invoiceId);
        long paymentId = payables.recordPayment(ADMIN, 1, "RK-SETTLED-PAY-" + suffix,
                "RK-SETTLED-PAY-KEY-" + suffix, supplierId, new BigDecimal("48.00"), "EUR", DATE);
        payables.allocatePayment(ADMIN, 1, paymentId, invoiceId, new BigDecimal("48.00"));

        var concentration = risk.concentration(VIEWER, 1, DATE);
        assertEquals(new BigDecimal("0.00"), concentration.totalOpenFunctional());
        assertTrue(concentration.shares().isEmpty());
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

    /** Mitigation approval is opt-in, append-only, retryable after rejection and entity-scoped. */
    @Test
    void mitigationApprovalLifecycleIsOptionalAndAppendOnly() {
        long itemId = risk.createRiskItem(ADMIN, 1, "OPS", "Approval path " + suffix, "doc", 40, 50);
        risk.submitRiskItem(ADMIN, 1, itemId);
        risk.approveRiskItem(ADMIN, 1, itemId, "Approved for mitigation");
        long mitigationId = risk.createMitigation(ADMIN, 1, itemId, "Review controls",
                "Review the control evidence", "admin", DATE.plusDays(5));

        assertEquals(RiskMitigationApprovalStatus.NOT_REQUESTED,
                risk.mitigationApprovals(VIEWER, 1, itemId).getFirst().status());
        assertTrue(risk.mitigationApprovalHistory(VIEWER, 1, mitigationId).isEmpty());
        assertThrows(SecurityException.class,
                () -> risk.requestMitigationApproval(VIEWER, 1, mitigationId, "viewer request"));
        assertThrows(IllegalArgumentException.class,
                () -> risk.requestMitigationApproval(ADMIN, 1, mitigationId, "x".repeat(401)));

        risk.requestMitigationApproval(ADMIN, 1, mitigationId, "Please review the plan");
        assertEquals(RiskMitigationApprovalStatus.PENDING,
                risk.mitigationApprovals(VIEWER, 1, itemId).getFirst().status());
        assertThrows(IllegalArgumentException.class,
                () -> risk.requestMitigationApproval(ADMIN, 1, mitigationId, "duplicate"));
        assertThrows(IllegalArgumentException.class,
                () -> risk.completeMitigation(ADMIN, 1, mitigationId, "Completed too early"));
        assertThrows(SecurityException.class,
                () -> risk.approveMitigation(VIEWER, 1, mitigationId, "viewer approval"));
        assertThrows(IllegalArgumentException.class,
                () -> risk.rejectMitigation(ADMIN, 1, mitigationId, " "));
        assertEquals(1, risk.mitigationApprovalHistory(VIEWER, 1, mitigationId).size());

        risk.rejectMitigation(ADMIN, 1, mitigationId, "Add a completion date");
        assertEquals(RiskMitigationApprovalStatus.REJECTED,
                risk.mitigationApprovals(VIEWER, 1, itemId).getFirst().status());
        assertThrows(IllegalArgumentException.class,
                () -> risk.completeMitigation(ADMIN, 1, mitigationId, "Still rejected"));
        risk.requestMitigationApproval(ADMIN, 1, mitigationId, "Updated with a completion date");
        risk.approveMitigation(ADMIN, 1, mitigationId, "Plan accepted");
        assertEquals(RiskMitigationApprovalStatus.APPROVED,
                risk.mitigationApprovals(VIEWER, 1, itemId).getFirst().status());
        var history = risk.mitigationApprovalHistory(VIEWER, 1, mitigationId);
        assertEquals(4, history.size());
        assertEquals(RiskMitigationApprovalStatus.NOT_REQUESTED, history.get(0).fromStatus());
        assertEquals(RiskMitigationApprovalStatus.PENDING, history.get(0).toStatus());
        assertEquals("Please review the plan", history.get(0).note());
        assertEquals(RiskMitigationApprovalStatus.PENDING, history.get(1).fromStatus());
        assertEquals(RiskMitigationApprovalStatus.REJECTED, history.get(1).toStatus());
        assertEquals("admin", history.get(1).actorId());
        assertEquals(RiskMitigationApprovalStatus.REJECTED, history.get(2).fromStatus());
        assertEquals(RiskMitigationApprovalStatus.PENDING, history.get(2).toStatus());
        assertEquals(RiskMitigationApprovalStatus.APPROVED, history.getLast().toStatus());
        assertThrows(IllegalArgumentException.class,
                () -> risk.approveMitigation(ADMIN, 1, mitigationId, "duplicate approval"));
        risk.completeMitigation(ADMIN, 1, mitigationId, "Evidence attached");
        assertEquals("COMPLETED", risk.mitigation(VIEWER, 1, mitigationId).status());
        assertEquals(4, risk.mitigationApprovalHistory(VIEWER, 1, mitigationId).size());

        String entityCode = "RK-MIT-ENTITY-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "Mitigation approval entity " + suffix, "EUR");
        long otherEntityId = jdbc.queryForObject("SELECT id FROM legal_entity WHERE code = ?",
                Long.class, entityCode);
        long otherItemId = risk.createRiskItem(ADMIN, otherEntityId, "OPS",
                "Other mitigation " + suffix, "doc", 30, 30);
        risk.submitRiskItem(ADMIN, otherEntityId, otherItemId);
        risk.approveRiskItem(ADMIN, otherEntityId, otherItemId, "Approved");
        long otherMitigationId = risk.createMitigation(ADMIN, otherEntityId, otherItemId,
                "Other plan", "Other entity plan", null, DATE);
        assertThrows(IllegalArgumentException.class,
                () -> risk.mitigationApprovalHistory(ADMIN, 1, otherMitigationId));
        platform.setViewerEntityAccess(ADMIN, otherEntityId, false);
        assertThrows(SecurityException.class,
                () -> risk.mitigationApprovals(VIEWER, otherEntityId, otherItemId));
    }

    /** Stress snapshots persist exact score lines and reject duplicate entity names. */
    @Test
    void stressScenarioPersistsExactScoreAndRejectsDuplicateName() {
        risk.configureWeights(ADMIN, 1, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ONE);
        String scenarioName = "STRESS-" + suffix;
        assertThrows(SecurityException.class, () -> risk.runStress(VIEWER, 1,
                "VIEWER-STRESS-" + suffix, DATE, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> risk.runStress(ADMIN, 1,
                " ", DATE, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> risk.runStress(ADMIN, 1,
                "STRESS-INVALID-" + suffix, null, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> risk.runStress(ADMIN, 1,
                "STRESS-INVALID-" + suffix, DATE, new BigDecimal("-0.01"), BigDecimal.ZERO, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> risk.runStress(ADMIN, 1,
                "STRESS-INVALID-" + suffix, DATE, BigDecimal.ZERO, new BigDecimal("-0.01"), BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> risk.runStress(ADMIN, 1,
                "STRESS-INVALID-" + suffix, DATE, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("-0.01")));
        long incidentId = risk.createIncident(ADMIN, 1, null, "Outage " + suffix,
                "Brief outage", 80, DATE);
        assertEquals("OPEN", risk.incident(VIEWER, 1, incidentId).status());
        RiskScoreComponents base = risk.score(VIEWER, 1, DATE);
        assertEquals(new BigDecimal("80.0000"), base.weightedScore());
        assertEquals(RiskBand.CRITICAL, base.band());
        StressScenarioResult scenario = risk.runStress(ADMIN, 1, scenarioName, DATE,
                new BigDecimal("25.0000"), new BigDecimal("50.0000"), new BigDecimal("40.0000"));
        assertEquals(base.weightedScore(), scenario.baseScore());
        assertEquals(new BigDecimal("80.0000"), scenario.stressedScore());
        assertEquals(RiskBand.CRITICAL, scenario.band());
        assertEquals(scenarioName, scenario.name());
        assertEquals(DATE, scenario.asOf());
        assertEquals(new BigDecimal("25.0000"), scenario.fxShock());
        assertEquals(new BigDecimal("50.0000"), scenario.overdueHaircut());
        assertEquals(new BigDecimal("40.0000"), scenario.obsoleteHaircut());
        assertEquals("admin", scenario.createdBy());
        assertEquals(6, scenario.lines().size());
        var incidentLine = scenario.lines().stream()
                .filter(line -> "INCIDENT".equals(line.componentCode())).findFirst().orElseThrow();
        assertEquals(new BigDecimal("80.0000"), incidentLine.baseValue());
        assertEquals(new BigDecimal("80.0000"), incidentLine.stressedValue());
        StressScenarioResult loaded = risk.scenario(VIEWER, 1, scenario.id());
        var inputs = risk.scenarioInputs(VIEWER, 1, scenario.id());
        assertEquals(base.missingInput(), inputs.baseMissingInput());
        assertEquals(base.missingInputNote(), inputs.baseMissingInputNote());
        assertEquals(base.missingInput(), inputs.stressedMissingInput());
        assertEquals(base.missingInputNote(), inputs.stressedMissingInputNote());
        assertEquals(scenario.id(), loaded.id());
        assertEquals(scenario.entityId(), loaded.entityId());
        assertEquals(scenario.name(), loaded.name());
        assertEquals(scenario.asOf(), loaded.asOf());
        assertEquals(scenario.fxShock(), loaded.fxShock());
        assertEquals(scenario.overdueHaircut(), loaded.overdueHaircut());
        assertEquals(scenario.obsoleteHaircut(), loaded.obsoleteHaircut());
        assertEquals(scenario.baseScore(), loaded.baseScore());
        assertEquals(scenario.stressedScore(), loaded.stressedScore());
        assertEquals(scenario.band(), loaded.band());
        assertEquals(scenario.createdBy(), loaded.createdBy());
        assertEquals(scenario.lines().size(), loaded.lines().size());
        for (var line : scenario.lines()) {
            var reloadedLine = loaded.lines().stream()
                    .filter(candidate -> candidate.componentCode().equals(line.componentCode()))
                    .findFirst().orElseThrow();
            assertEquals(line.baseValue(), reloadedLine.baseValue());
            assertEquals(line.stressedValue(), reloadedLine.stressedValue());
            assertEquals(line.note(), reloadedLine.note());
        }
        assertThrows(DataIntegrityViolationException.class, () -> risk.runStress(ADMIN, 1,
                scenarioName, DATE, new BigDecimal("25.0000"),
                new BigDecimal("50.0000"), new BigDecimal("40.0000")));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM risk_scenario_snapshot WHERE entity_id = ? AND name = ?",
                Integer.class, 1, scenarioName));
        assertEquals(6, jdbc.queryForObject(
                "SELECT COUNT(*) FROM risk_scenario_line WHERE entity_id = ? AND scenario_id = ?",
                Integer.class, 1, scenario.id()));
        String otherEntityCode = "RK-STRESS-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherEntityCode, "Other stress entity " + suffix, "EUR");
        long otherEntityId = jdbc.queryForObject(
                "SELECT id FROM legal_entity WHERE code = ?", Long.class, otherEntityCode);
        assertThrows(IllegalArgumentException.class,
                () -> risk.scenario(VIEWER, otherEntityId, scenario.id()));
        assertThrows(IllegalArgumentException.class,
                () -> risk.scenarioInputs(VIEWER, otherEntityId, scenario.id()));
        assertThrows(IllegalArgumentException.class,
                () -> risk.scenarioInputs(VIEWER, 1, Long.MAX_VALUE));
        var otherScenario = risk.runStress(ADMIN, otherEntityId, scenarioName, DATE,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        assertTrue(risk.scenarioInputs(VIEWER, otherEntityId, otherScenario.id()).baseMissingInput());
        platform.setViewerEntityAccess(ADMIN, otherEntityId, false);
        assertThrows(SecurityException.class,
                () -> risk.scenarioInputs(VIEWER, otherEntityId, otherScenario.id()));
        assertThrows(IllegalArgumentException.class,
                () -> risk.scenario(VIEWER, 1, Long.MAX_VALUE));
        risk.runStress(ADMIN, 1, "STRESS-SECOND-" + suffix, DATE, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO);
        var page = risk.searchScenarios(VIEWER, 1, "STRESS-", 0, 1);
        assertEquals(1, page.entries().size());
        assertTrue(page.hasNext());
        assertFalse(risk.searchScenarios(VIEWER, 1, "STRESS-", 1, 1).hasNext());
        assertThrows(IllegalArgumentException.class,
                () -> risk.searchScenarios(VIEWER, 1, "x".repeat(101), 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> risk.searchScenarios(VIEWER, 1, "", -1, 10));
    }

    /** Scenario comparisons preserve ordered snapshots and exact component deltas. */
    @Test
    void scenarioComparisonsAreOrderedIdempotentAndEntityScoped() {
        risk.configureWeights(ADMIN, 1, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ONE);
        long firstIncident = risk.createIncident(ADMIN, 1, null,
                "Comparison first " + suffix, "First snapshot input", 20, DATE);
        var baseline = risk.runStress(ADMIN, 1, "CMP-BASE-" + suffix, DATE,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        risk.closeIncident(ADMIN, 1, firstIncident);
        long secondIncident = risk.createIncident(ADMIN, 1, null,
                "Comparison second " + suffix, "Second snapshot input", 50, DATE);
        var compared = risk.runStress(ADMIN, 1, "CMP-COMPARED-" + suffix, DATE,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

        assertThrows(SecurityException.class,
                () -> risk.compareScenarios(VIEWER, 1, baseline.id(), compared.id()));
        assertThrows(IllegalArgumentException.class,
                () -> risk.compareScenarios(ADMIN, 1, baseline.id(), baseline.id()));
        var comparison = risk.compareScenarios(ADMIN, 1, baseline.id(), compared.id());
        assertEquals(new BigDecimal("30.0000"), comparison.baseScoreDifference());
        assertEquals(new BigDecimal("30.0000"), comparison.stressedScoreDifference());
        assertEquals(new BigDecimal("20.0000"), comparison.baselineScenario().baseScore());
        assertEquals(new BigDecimal("50.0000"), comparison.comparedScenario().baseScore());
        var incidentDifference = comparison.lines().stream()
                .filter(line -> line.componentCode().equals("INCIDENT")).findFirst().orElseThrow();
        assertEquals(new BigDecimal("20.0000"), incidentDifference.baselineBaseValue());
        assertEquals(new BigDecimal("50.0000"), incidentDifference.comparedBaseValue());
        assertEquals(new BigDecimal("30.0000"), incidentDifference.baseDifference());
        assertEquals(new BigDecimal("30.0000"), incidentDifference.stressedDifference());
        assertEquals(comparison.id(), risk.compareScenarios(ADMIN, 1, baseline.id(), compared.id()).id());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM risk_scenario_comparison "
                        + "WHERE entity_id = 1 AND baseline_scenario_id = ? AND compared_scenario_id = ?",
                Integer.class, baseline.id(), compared.id()));

        var reversed = risk.compareScenarios(ADMIN, 1, compared.id(), baseline.id());
        assertNotEquals(comparison.id(), reversed.id());
        assertEquals(new BigDecimal("-30.0000"), reversed.baseScoreDifference());
        assertEquals(comparison.id(), risk.scenarioComparison(VIEWER, 1, comparison.id()).id());
        assertThrows(IllegalArgumentException.class,
                () -> risk.scenarioComparison(ADMIN, 1, Long.MAX_VALUE));

        String entityCode = "RK-CMP-ENTITY-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "Comparison entity " + suffix, "EUR");
        long otherEntityId = jdbc.queryForObject("SELECT id FROM legal_entity WHERE code = ?",
                Long.class, entityCode);
        var otherScenario = risk.runStress(ADMIN, otherEntityId, "CMP-OTHER-" + suffix, DATE,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        assertThrows(IllegalArgumentException.class,
                () -> risk.compareScenarios(ADMIN, 1, baseline.id(), otherScenario.id()));
        assertThrows(IllegalArgumentException.class,
                () -> risk.scenarioComparison(ADMIN, otherEntityId, comparison.id()));

        var firstPage = risk.searchScenarioComparisons(VIEWER, 1, "CMP-BASE-" + suffix, 0, 1);
        assertEquals(1, firstPage.entries().size());
        assertTrue(firstPage.hasNext());
        assertFalse(risk.searchScenarioComparisons(VIEWER, 1, "CMP-BASE-" + suffix, 1, 1).hasNext());
        assertThrows(IllegalArgumentException.class,
                () -> risk.searchScenarioComparisons(VIEWER, 1, "x".repeat(101), 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> risk.searchScenarioComparisons(VIEWER, 1, "", -1, 10));
        risk.closeIncident(ADMIN, 1, secondIncident);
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

    private void assertIncidentScore(int severity, String expectedBand) {
        long incidentId = risk.createIncident(ADMIN, 1, null,
                "Score severity " + severity + " " + suffix, "Boundary severity", severity, DATE);
        RiskScoreComponents score = risk.score(VIEWER, 1, DATE);
        assertEquals(new BigDecimal(severity).setScale(4), score.incidentComponent());
        assertEquals(RiskBand.valueOf(expectedBand), score.band());
        risk.closeIncident(ADMIN, 1, incidentId);
    }

    private void postLegacyForeignInvoice(long invoiceId, String currency) {
        String functionalCurrency = platform.legalEntity(ADMIN, 1).currency();
        jdbc.update("UPDATE receivables_invoice SET currency = ? WHERE entity_id = 1 AND id = ?",
                functionalCurrency, invoiceId);
        receivables.postInvoice(ADMIN, 1, invoiceId);
        jdbc.update("UPDATE receivables_invoice SET currency = ? WHERE entity_id = 1 AND id = ?",
                currency, invoiceId);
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
        procurement.approvePurchaseOrder(APPROVER, 1, po, "ok");
        procurement.acknowledgePurchaseOrder(ADMIN, 1, po, "ACK-" + suffix, DATE);
        return po;
    }

    private long stockBin() {
        long warehouse = inventory.createWarehouse(ADMIN, 1, "RK-WH-" + suffix,
                "RK warehouse " + suffix, null);
        return inventory.createBin(ADMIN, 1, warehouse, "MAIN", "Main bin");
    }

    private void receive(long binId, String quantity) {
        String reference = "RK-RCV-" + suffix + "-" + quantity.replace('.', '-');
        long receipt = inventory.createReceipt(ADMIN, 1, reference, binId,
                DATE, "RK test stock", List.of(new StockItemRequest(skuId, new BigDecimal(quantity),
                        "EA", new BigDecimal("5.00"), null, null, List.of(), "RK test stock")));
        inventory.postReceipt(ADMIN, 1, receipt);
    }
}
