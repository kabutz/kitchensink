// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.risk.api.CustomerCreditExposure;
import org.kitchensink.erp.risk.api.FxSensitivity;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;

/** Verifies as-of FX normalization, paging, entity boundaries and failed-snapshot recovery. */
@SpringBootTest(classes = RiskTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:risk_currency_normalization;DB_CLOSE_DELAY=-1",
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
class RiskCurrencyNormalizationTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate RATE_AS_OF = LocalDate.of(2023, 6, 15);
    private static final LocalDate INVOICE_DATE = RATE_AS_OF;
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired private RiskService risk;
    @Autowired private AccountingService accounting;
    @Autowired private PricingService pricing;
    @Autowired private ReceivablesService receivables;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private SalesService sales;
    @Autowired private PayablesService payables;
    @Autowired private ProcurementService procurement;
    @Autowired private InventoryService inventory;
    @Autowired private JdbcTemplate jdbc;

    private String suffix;
    private long customerId;
    private String taxCategory;

    /** Creates a customer and deterministic USD invoice fixture. */
    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("FY23-RISK-FX"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY23-RISK-FX", LocalDate.of(2023, 1, 1),
                    LocalDate.of(2023, 12, 31));
        }
        customerId = createCustomer(1, "RISK-FX-CUSTOMER-" + suffix,
                "RISK FX customer " + suffix);
        taxCategory = "RISK-FX-VAT-" + suffix;
        createTaxCategory(1, taxCategory);
        receivables.configurePaymentTerms(ADMIN, 1, 30);
    }

    @Test
    void directQuoteLookupFindsEligibleRateBeyondFirstPageAndHonorsAsOfBoundaries() {
        long invoiceId = createInvoice(1, customerId, taxCategory, "RISK-FX-DIRECT-" + suffix,
                "RISK-FX-DIRECT-KEY-" + suffix, "USD", new BigDecimal("100.00"));
        assertEquals(invoiceId, createInvoice(1, customerId, taxCategory, "RISK-FX-DIRECT-" + suffix,
                "RISK-FX-DIRECT-KEY-" + suffix, "USD", new BigDecimal("100.00")));
        assertThrows(IllegalArgumentException.class,
                () -> createInvoice(1, customerId, taxCategory, "RISK-FX-DIRECT-" + suffix,
                        "RISK-FX-DIRECT-KEY-" + suffix, "USD", new BigDecimal("101.00")));
        assertEquals(new BigDecimal("0.00"), risk.exposure(VIEWER, 1, customerId, RATE_AS_OF).openArFunctional());

        pricing.setFxRate(ADMIN, 1, "USD", "EUR", RATE_AS_OF, new BigDecimal("0.800000"));
        for (int day = 1; day <= 100; day++) {
            pricing.setFxRate(ADMIN, 1, "USD", "EUR", RATE_AS_OF.plusDays(day),
                    new BigDecimal("0.500000"));
        }
        postLegacyForeignInvoice(1, invoiceId, "USD");

        CustomerCreditExposure onBoundary = risk.exposure(VIEWER, 1, customerId, RATE_AS_OF);
        assertEquals(new BigDecimal("96.00"), onBoundary.openArFunctional());
        assertEquals(new BigDecimal("96.00"), onBoundary.exposureFunctional());
        assertFalse(onBoundary.missingFx());
        assertTrue(onBoundary.missingFxCurrencies().isEmpty());
        FxSensitivity sensitivity = risk.fxSensitivity(VIEWER, 1, RATE_AS_OF, new BigDecimal("10.00"));
        assertEquals(new BigDecimal("96.00"), sensitivity.openForeignArFunctional());
        assertEquals(new BigDecimal("9.60"), sensitivity.pnlSensitivity());

        CustomerCreditExposure beforeBoundary = risk.exposure(VIEWER, 1, customerId, RATE_AS_OF.minusDays(1));
        assertEquals(new BigDecimal("0.00"), beforeBoundary.openArFunctional());
        assertTrue(beforeBoundary.missingFx());
        assertTrue(beforeBoundary.missingFxCurrencies().contains("USD/EUR"));
        CustomerCreditExposure afterBoundary = risk.exposure(VIEWER, 1, customerId, RATE_AS_OF.plusDays(1));
        assertEquals(new BigDecimal("60.00"), afterBoundary.openArFunctional());
        assertFalse(afterBoundary.missingFx());
        assertThrows(IllegalArgumentException.class, () -> risk.exposure(VIEWER, 1, customerId, null));
        assertThrows(SecurityException.class,
                () -> risk.runStress(VIEWER, 1, "RISK-FX-DENIED-" + suffix, RATE_AS_OF,
                        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
    }

    @Test
    void inverseQuoteLookupFindsEligibleRateBeyondFirstPage() {
        long invoiceId = createInvoice(1, customerId, taxCategory, "RISK-FX-INVERSE-" + suffix,
                "RISK-FX-INVERSE-KEY-" + suffix, "USD", new BigDecimal("100.00"));
        pricing.setFxRate(ADMIN, 1, "EUR", "USD", RATE_AS_OF, new BigDecimal("0.800000"));
        for (int day = 1; day <= 100; day++) {
            pricing.setFxRate(ADMIN, 1, "EUR", "USD", RATE_AS_OF.plusDays(day),
                    new BigDecimal("0.500000"));
        }
        postLegacyForeignInvoice(1, invoiceId, "USD");

        CustomerCreditExposure exposure = risk.exposure(VIEWER, 1, customerId, RATE_AS_OF);
        assertEquals(new BigDecimal("150.00"), exposure.openArFunctional());
        assertFalse(exposure.missingFx());
        assertEquals(new BigDecimal("15.00"),
                risk.fxSensitivity(VIEWER, 1, RATE_AS_OF, new BigDecimal("10.00")).pnlSensitivity());
    }

    @Test
    void currencyRatesAndInvoiceRetriesRemainEntityScoped() {
        String reference = "RISK-FX-SHARED-" + suffix;
        String sourceKey = "RISK-FX-SHARED-KEY-" + suffix;
        long firstInvoiceId = createInvoice(1, customerId, taxCategory, reference, sourceKey,
                "USD", new BigDecimal("100.00"));
        pricing.setFxRate(ADMIN, 1, "EUR", "USD", RATE_AS_OF, new BigDecimal("0.800000"));
        postLegacyForeignInvoice(1, firstInvoiceId, "USD");

        String entityCode = "RISK-FX-ENTITY-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "Risk FX entity " + suffix, "GBP");
        long otherEntityId = jdbc.queryForObject("SELECT id FROM legal_entity WHERE code = ?",
                Long.class, entityCode);
        platform.createFiscalPeriod(ADMIN, otherEntityId, "FY23-RISK-FX-" + suffix,
                LocalDate.of(2023, 1, 1), LocalDate.of(2023, 12, 31));
        long arAccountId = accounting.createAccount(ADMIN, otherEntityId, "1100", "Accounts receivable",
                org.kitchensink.erp.accounting.api.AccountType.ASSET, null);
        long revenueAccountId = accounting.createAccount(ADMIN, otherEntityId, "4000", "Revenue",
                org.kitchensink.erp.accounting.api.AccountType.REVENUE, null);
        long outputVatAccountId = accounting.createAccount(ADMIN, otherEntityId, "2200", "Output VAT",
                org.kitchensink.erp.accounting.api.AccountType.LIABILITY, null);
        accounting.mapAccount(ADMIN, otherEntityId, AccountRole.ACCOUNTS_RECEIVABLE, arAccountId);
        accounting.mapAccount(ADMIN, otherEntityId, AccountRole.REVENUE, revenueAccountId);
        accounting.mapAccount(ADMIN, otherEntityId, AccountRole.OUTPUT_VAT, outputVatAccountId);
        long otherCustomerId = createCustomer(otherEntityId, "RISK-FX-OTHER-" + suffix,
                "Risk FX other customer " + suffix);
        String otherTaxCategory = "RISK-FX-OTHER-VAT-" + suffix;
        createTaxCategory(otherEntityId, otherTaxCategory);
        receivables.configurePaymentTerms(ADMIN, otherEntityId, 30);
        pricing.setFxRate(ADMIN, otherEntityId, "GBP", "USD", RATE_AS_OF, new BigDecimal("0.600000"));
        long otherInvoiceId = createInvoice(otherEntityId, otherCustomerId, otherTaxCategory, reference,
                sourceKey, "USD", new BigDecimal("100.00"));
        assertNotEquals(firstInvoiceId, otherInvoiceId);
        assertEquals(otherInvoiceId, createInvoice(otherEntityId, otherCustomerId, otherTaxCategory,
                reference, sourceKey, "USD", new BigDecimal("100.00")));
        postLegacyForeignInvoice(otherEntityId, otherInvoiceId, "USD");

        assertEquals(new BigDecimal("150.00"), risk.exposure(ADMIN, 1, customerId, RATE_AS_OF).openArFunctional());
        assertEquals(new BigDecimal("200.00"),
                risk.exposure(ADMIN, otherEntityId, otherCustomerId, RATE_AS_OF).openArFunctional());
        assertThrows(IllegalArgumentException.class,
                () -> risk.exposure(ADMIN, 1, otherCustomerId, RATE_AS_OF));
        assertThrows(IllegalArgumentException.class,
                () -> pricing.setFxRate(ADMIN, 1, "EUR", "USD", RATE_AS_OF, new BigDecimal("0.800000")));
        assertEquals(new BigDecimal("150.00"), risk.exposure(ADMIN, 1, customerId, RATE_AS_OF).openArFunctional());
        platform.setViewerEntityAccess(ADMIN, otherEntityId, false);
        assertThrows(SecurityException.class,
                () -> risk.exposure(VIEWER, otherEntityId, otherCustomerId, RATE_AS_OF));
        assertThrows(SecurityException.class,
                () -> pricing.setFxRate(VIEWER, 1, "EUR", "USD", RATE_AS_OF.plusDays(101),
                        new BigDecimal("0.900000")));
    }

    @Test
    void failedFxSourceDoesNotPersistScenarioAndRetryRecovers() {
        long invoiceId = createInvoice(1, customerId, taxCategory, "RISK-FX-RECOVERY-" + suffix,
                "RISK-FX-RECOVERY-KEY-" + suffix, "USD", new BigDecimal("100.00"));
        pricing.setFxRate(ADMIN, 1, "USD", "EUR", RATE_AS_OF, new BigDecimal("0.800000"));
        postLegacyForeignInvoice(1, invoiceId, "USD");
        String scenarioName = "RISK-FX-RECOVERY-SCENARIO-" + suffix;
        PricingService brokenPricing = mock(PricingService.class);
        when(brokenPricing.searchFxRates(any(Actor.class), eq(1L), eq("USD"), eq("EUR"), eq(0), eq(100)))
                .thenThrow(new IllegalStateException("Pricing FX unavailable"));
        JdbcRiskService brokenRisk = new JdbcRiskService(jdbc, platform, crm, sales, receivables,
                payables, procurement, inventory, brokenPricing);

        assertEquals("Pricing FX unavailable", assertThrows(IllegalStateException.class,
                () -> brokenRisk.runStress(ADMIN, 1, scenarioName, RATE_AS_OF,
                        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO)).getMessage());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM risk_scenario_snapshot "
                        + "WHERE entity_id = 1 AND name = ?", Integer.class, scenarioName));

        var saved = risk.runStress(ADMIN, 1, scenarioName, RATE_AS_OF,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        assertEquals(saved.id(), risk.scenario(VIEWER, 1, saved.id()).id());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM risk_scenario_snapshot "
                        + "WHERE entity_id = 1 AND name = ?", Integer.class, scenarioName));
    }

    private long createCustomer(long entityId, String reference, String name) {
        long accountId = crm.createAccount(ADMIN, entityId, reference, name,
                AccountType.ORGANIZATION, null, reference + "-EXTERNAL", null);
        crm.setCreditStatus(ADMIN, entityId, accountId, CreditStatus.APPROVED);
        return accountId;
    }

    private void createTaxCategory(long entityId, String code) {
        pricing.createTaxCategory(ADMIN, entityId, code, "Risk FX exclusive VAT " + suffix);
        pricing.createTaxRule(ADMIN, entityId, code, new BigDecimal("20.00"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
    }

    private long createInvoice(long entityId, long accountId, String taxCode, String reference,
                               String sourceKey, String currency, BigDecimal unitPrice) {
        return receivables.createManualInvoice(ADMIN, entityId, reference, sourceKey, accountId,
                currency, INVOICE_DATE, "DE", List.of(new ManualInvoiceLineRequest(null,
                        "Risk FX test invoice", BigDecimal.ONE, unitPrice, taxCode)));
    }

    private void postLegacyForeignInvoice(long entityId, long invoiceId, String currency) {
        String functionalCurrency = platform.legalEntity(ADMIN, entityId).currency();
        jdbc.update("UPDATE receivables_invoice SET currency = ? WHERE entity_id = ? AND id = ?",
                functionalCurrency, entityId, invoiceId);
        receivables.postInvoice(ADMIN, entityId, invoiceId);
        jdbc.update("UPDATE receivables_invoice SET currency = ? WHERE entity_id = ? AND id = ?",
                currency, entityId, invoiceId);
    }
}