// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.risk.api.RiskMitigationApprovalStatus;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.risk.api.StressScenarioInputs;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Verifies legacy upgrade, atomic recovery and immutable input metadata across file DB restarts. */
class RiskSnapshotPersistenceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor APPROVER = new Actor("procurement-approver", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    @TempDir Path directory;

    /** Upgrades a genuine V22001 database, then reloads new snapshot metadata after restart. */
    @Test
    void upgradeRollbackAndRestartPreserveInputAssessments() {
        long legacyId;
        long legacyRiskItemId;
        long legacyMitigationId;
        try (var context = open("--spring.flyway.target=22001")) {
            var jdbc = context.getBean(JdbcTemplate.class);
            jdbc.update("INSERT INTO risk_scenario_snapshot (entity_id, name, as_of, fx_shock, "
                    + "overdue_haircut, obsolete_haircut, base_score, stressed_score, band, created_by) "
                    + "VALUES (1, 'LEGACY', ?, 0, 0, 0, 12, 12, 'LOW', 'admin')", DATE);
            legacyId = jdbc.queryForObject("SELECT id FROM risk_scenario_snapshot WHERE name='LEGACY'", Long.class);
            var risk = context.getBean(RiskService.class);
            legacyRiskItemId = risk.createRiskItem(ADMIN, 1, "OPS", "Legacy mitigation item",
                    "Existing task must remain optional", 30, 40);
            risk.submitRiskItem(ADMIN, 1, legacyRiskItemId);
            risk.approveRiskItem(ADMIN, 1, legacyRiskItemId, "Approved");
            legacyMitigationId = risk.createMitigation(ADMIN, 1, legacyRiskItemId,
                    "Legacy mitigation", "Created before V22003", null, DATE);
        }
        long scenarioId;
        StressScenarioInputs expected;
        try (var context = open()) {
            var risk = context.getBean(RiskService.class);
            var jdbc = context.getBean(JdbcTemplate.class);
            assertEquals(new StressScenarioInputs(legacyId, null, null, null, null),
                    risk.scenarioInputs(VIEWER, 1, legacyId));
            assertEquals(new BigDecimal("12.0000"), risk.scenario(VIEWER, 1, legacyId).baseScore());
            assertEquals(RiskMitigationApprovalStatus.NOT_REQUESTED,
                    risk.mitigationApprovals(VIEWER, 1, legacyRiskItemId).getFirst().status());
            assertTrue(risk.mitigationApprovalHistory(VIEWER, 1, legacyMitigationId).isEmpty());
            var tx = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
            assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(status -> {
                risk.runStress(ADMIN, 1, "RECOVER", DATE, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
                throw new IllegalStateException("Abort coupled operation");
            }));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM risk_scenario_snapshot WHERE name='RECOVER'", Integer.class));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM risk_scenario_line", Integer.class));
            var score = risk.score(VIEWER, 1, DATE);
            var scenario = risk.runStress(ADMIN, 1, "RECOVER", DATE, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
            scenarioId = scenario.id();
            expected = new StressScenarioInputs(scenarioId, score.missingInput(), score.missingInputNote(),
                    score.missingInput(), score.missingInputNote());
            assertEquals(expected, risk.scenarioInputs(VIEWER, 1, scenarioId));
            assertTrue(expected.baseMissingInput());
            risk.createIncident(ADMIN, 1, null, "New incident", "After snapshot", 99, DATE);
            assertNotEquals(score, risk.score(VIEWER, 1, DATE));
            assertEquals(expected, risk.scenarioInputs(VIEWER, 1, scenarioId));
            assertThrows(IllegalArgumentException.class, () -> risk.scenarioInputs(null, 1, scenarioId));

            // A required upstream failure must abort scoring rather than fabricate a safe score.
            var brokenCrm = mock(CrmService.class);
            when(brokenCrm.searchAccounts(any(), anyLong(), anyString(), anyInt(), anyInt()))
                    .thenThrow(new IllegalStateException("CRM unavailable"));
            var brokenRisk = new JdbcRiskService(jdbc, context.getBean(PlatformService.class), brokenCrm,
                    context.getBean(SalesService.class), context.getBean(ReceivablesService.class),
                    context.getBean(PayablesService.class), context.getBean(ProcurementService.class),
                    context.getBean(InventoryService.class), context.getBean(PricingService.class));
            assertEquals("CRM unavailable", assertThrows(IllegalStateException.class,
                    () -> brokenRisk.score(VIEWER, 1, DATE)).getMessage());
        }
        try (var context = open()) {
            var risk = context.getBean(RiskService.class);
            assertEquals(expected, risk.scenarioInputs(VIEWER, 1, scenarioId));
            assertEquals(6, risk.scenario(VIEWER, 1, scenarioId).lines().size());
            assertEquals(new StressScenarioInputs(legacyId, null, null, null, null),
                    risk.scenarioInputs(VIEWER, 1, legacyId));
        }
    }

    /** Posted AP coverage survives file reload; rolling back settlement retains exact exposure. */
    @Test
    void billedSupplierCommitmentSurvivesRestartAndSettlementRollback() {
        long supplierId;
        long invoiceId;
        try (var context = open()) {
            var platform = context.getBean(PlatformService.class);
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
            platform.createLocalPersona(ADMIN, APPROVER.id(), "Procurement approver", Actor.Role.ADMIN);
            var crm = context.getBean(CrmService.class);
            supplierId = crm.createAccount(ADMIN, 1, "PERSIST-SUP", "Persisted supplier",
                    org.kitchensink.erp.crm.api.AccountType.ORGANIZATION, null, null, "PERSIST-VENDOR");
            var catalog = context.getBean(org.kitchensink.erp.catalog.api.CatalogService.class);
            catalog.createFamily(ADMIN, 1, "PERSIST", "Persistence family");
            catalog.createCategory(ADMIN, 1, "PERSIST", "Persistence category", null);
            catalog.createUnit(ADMIN, 1, "RKE", "Risk each", "COUNT", BigDecimal.ONE);
            long skuId = catalog.createProduct(ADMIN, 1, "PERSIST-SKU", "Persistence part",
                    "PERSIST", "PERSIST", "RKE", org.kitchensink.erp.catalog.api.TrackingPolicy.BULK,
                    null, null, null, null, null, java.util.Map.of());
            catalog.changeLifecycle(ADMIN, 1, skuId, org.kitchensink.erp.catalog.api.CatalogLifecycle.ACTIVE);
            var pricing = context.getBean(PricingService.class);
            pricing.createTaxCategory(ADMIN, 1, "PERSIST-VAT", "Illustrative VAT");
            pricing.createTaxRule(ADMIN, 1, "PERSIST-VAT", new BigDecimal("20"), false,
                    LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
            var procurement = context.getBean(ProcurementService.class);
            procurement.configure(ADMIN, 1, new BigDecimal("10000"), BigDecimal.ZERO);
            long orderId = procurement.createPurchaseOrder(ADMIN, 1, "PERSIST-PO", supplierId, "EUR", DATE,
                    java.util.List.of(new org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest(
                            skuId, new BigDecimal("10"), "RKE", new BigDecimal("50"), null)));
            procurement.submitPurchaseOrder(ADMIN, 1, orderId);
            procurement.approvePurchaseOrder(APPROVER, 1, orderId, "Approved");
            procurement.acknowledgePurchaseOrder(ADMIN, 1, orderId, "PERSIST-ACK", DATE);
            var ap = context.getBean(PayablesService.class);
            invoiceId = ap.createSupplierInvoice(ADMIN, 1, "PERSIST-AP", "PERSIST-AP-KEY", supplierId,
                    orderId, DATE, "PERSIST-SUP-INV", java.util.List.of(
                            new org.kitchensink.erp.payables.api.PayableInvoiceLineRequest(1,
                                    new BigDecimal("5"), new BigDecimal("50"), "PERSIST-VAT", null, null)));
            ap.matchInvoice(ADMIN, 1, invoiceId);
            ap.submitForApproval(ADMIN, 1, invoiceId, "Approved advance billing");
            ap.approve(ADMIN, 1, invoiceId, "Approved");
            ap.postInvoice(ADMIN, 1, invoiceId);
            assertEquals(new BigDecimal("550.00"), context.getBean(RiskService.class)
                    .concentration(VIEWER, 1, DATE).totalOpenFunctional());
        }
        try (var context = open()) {
            var risk = context.getBean(RiskService.class);
            assertEquals(new BigDecimal("550.00"), risk.concentration(VIEWER, 1, DATE).totalOpenFunctional());
            var ap = context.getBean(PayablesService.class);
            var tx = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
            assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(status -> {
                long paymentId = ap.recordPayment(ADMIN, 1, "PERSIST-PAY", "PERSIST-PAY-KEY",
                        supplierId, new BigDecimal("300.00"), "EUR", DATE);
                ap.allocatePayment(ADMIN, 1, paymentId, invoiceId, new BigDecimal("300.00"));
                assertEquals(new BigDecimal("250.00"), risk.concentration(VIEWER, 1, DATE).totalOpenFunctional());
                throw new IllegalStateException("Abort coupled settlement");
            }));
            assertEquals(new BigDecimal("550.00"), risk.concentration(VIEWER, 1, DATE).totalOpenFunctional());
            long paymentId = ap.recordPayment(ADMIN, 1, "PERSIST-PAY", "PERSIST-PAY-KEY",
                    supplierId, new BigDecimal("300.00"), "EUR", DATE);
            ap.allocatePayment(ADMIN, 1, paymentId, invoiceId, new BigDecimal("300.00"));
        }
        try (var context = open()) {
            var concentration = context.getBean(RiskService.class).concentration(VIEWER, 1, DATE);
            assertEquals(new BigDecimal("0.00"), concentration.shares().getFirst().openApFunctional());
            assertEquals(new BigDecimal("250.00"), concentration.totalOpenFunctional());
        }
    }

    /** Approval history and ordered scenario comparisons roll back atomically and survive reload. */
    @Test
    void mitigationApprovalAndScenarioComparisonsSurviveRollbackAndRestart() {
        long mitigationId;
        long riskItemId;
        long baselineScenarioId;
        long comparedScenarioId;
        long comparisonId;
        try (var context = open()) {
            var risk = context.getBean(RiskService.class);
            var jdbc = context.getBean(JdbcTemplate.class);
            var tx = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
            riskItemId = risk.createRiskItem(ADMIN, 1, "OPS", "Persisted approval", "Control review", 40, 50);
            risk.submitRiskItem(ADMIN, 1, riskItemId);
            risk.approveRiskItem(ADMIN, 1, riskItemId, "Approved for mitigation");
            mitigationId = risk.createMitigation(ADMIN, 1, riskItemId, "Review controls",
                    "Collect evidence", "admin", DATE.plusDays(5));
            risk.requestMitigationApproval(ADMIN, 1, mitigationId, "Review the control plan");

            assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(status -> {
                risk.approveMitigation(ADMIN, 1, mitigationId, "Rolled-back approval");
                throw new IllegalStateException("Abort approval decision");
            }));
            assertEquals(RiskMitigationApprovalStatus.PENDING,
                    risk.mitigationApprovals(VIEWER, 1, riskItemId).getFirst().status());
            assertEquals(1, risk.mitigationApprovalHistory(VIEWER, 1, mitigationId).size());
            risk.approveMitigation(ADMIN, 1, mitigationId, "Approved after review");

            risk.configureWeights(ADMIN, 1, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ONE);
            long firstIncident = risk.createIncident(ADMIN, 1, null,
                    "Baseline incident", "Historical severity", 20, DATE);
            baselineScenarioId = risk.runStress(ADMIN, 1, "PERSIST-BASE", DATE,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO).id();
            risk.closeIncident(ADMIN, 1, firstIncident);
            long secondIncident = risk.createIncident(ADMIN, 1, null,
                    "Compared incident", "Changed severity", 50, DATE);
            comparedScenarioId = risk.runStress(ADMIN, 1, "PERSIST-COMPARED", DATE,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO).id();

            assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(status -> {
                risk.compareScenarios(ADMIN, 1, baselineScenarioId, comparedScenarioId);
                throw new IllegalStateException("Abort comparison record");
            }));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM risk_scenario_comparison",
                    Integer.class));
            var comparison = risk.compareScenarios(ADMIN, 1, baselineScenarioId, comparedScenarioId);
            comparisonId = comparison.id();
            assertEquals(new BigDecimal("30.0000"), comparison.baseScoreDifference());
            assertEquals(comparisonId,
                    risk.compareScenarios(ADMIN, 1, baselineScenarioId, comparedScenarioId).id());
            risk.closeIncident(ADMIN, 1, secondIncident);
        }
        try (var context = open()) {
            var risk = context.getBean(RiskService.class);
            assertEquals("OPEN", risk.mitigation(VIEWER, 1, mitigationId).status());
            assertEquals(RiskMitigationApprovalStatus.APPROVED,
                    risk.mitigationApprovals(VIEWER, 1, riskItemId).getFirst().status());
            var approvalHistory = risk.mitigationApprovalHistory(VIEWER, 1, mitigationId);
            assertEquals(2, approvalHistory.size());
            assertEquals(RiskMitigationApprovalStatus.APPROVED, approvalHistory.getLast().toStatus());
            var comparison = risk.scenarioComparison(VIEWER, 1, comparisonId);
            assertEquals(baselineScenarioId, comparison.baselineScenario().id());
            assertEquals(comparedScenarioId, comparison.comparedScenario().id());
            assertEquals(new BigDecimal("20.0000"), comparison.baselineScenario().baseScore());
            assertEquals(new BigDecimal("50.0000"), comparison.comparedScenario().baseScore());
            assertEquals(new BigDecimal("30.0000"), comparison.baseScoreDifference());
            assertEquals(6, comparison.lines().size());
            assertEquals(1, risk.searchScenarioComparisons(VIEWER, 1, "PERSIST-BASE", 0, 10)
                    .entries().size());
        }
    }
  
    /** A foreign-currency receivable and its as-of conversion survive a file-database restart. */
    @Test
    void fxNormalizedExposureAndScenarioSurviveRestart() {
        long customerId;
        long invoiceId;
        long scenarioId;
        BigDecimal baseScore;
        BigDecimal stressedScore;
        try (var context = open()) {
            var platform = context.getBean(PlatformService.class);
            if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("FY30-FX"))) {
                platform.createFiscalPeriod(ADMIN, 1, "FY30-FX", LocalDate.of(2030, 1, 1),
                        LocalDate.of(2030, 12, 31));
            }
            var crm = context.getBean(CrmService.class);
            customerId = crm.createAccount(ADMIN, 1, "PERSIST-FX-CUSTOMER", "Persistent FX customer",
                    org.kitchensink.erp.crm.api.AccountType.ORGANIZATION, null, "PERSIST-FX-EXTERNAL", null);
            crm.setCreditStatus(ADMIN, 1, customerId, org.kitchensink.erp.crm.api.CreditStatus.APPROVED);
            var pricing = context.getBean(PricingService.class);
            pricing.createTaxCategory(ADMIN, 1, "PERSIST-FX-VAT", "Persistent FX VAT");
            pricing.createTaxRule(ADMIN, 1, "PERSIST-FX-VAT", new BigDecimal("20.00"), false,
                    LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
            pricing.setFxRate(ADMIN, 1, "USD", "EUR", DATE, new BigDecimal("0.800000"));
            var receivables = context.getBean(ReceivablesService.class);
            var jdbc = context.getBean(JdbcTemplate.class);
            receivables.configurePaymentTerms(ADMIN, 1, 30);
            invoiceId = receivables.createManualInvoice(ADMIN, 1, "PERSIST-FX-INVOICE",
                    "PERSIST-FX-INVOICE-KEY", customerId, "USD", DATE, "DE",
                    java.util.List.of(new ManualInvoiceLineRequest(null, "Foreign-currency receivable",
                            BigDecimal.ONE, new BigDecimal("100.00"), "PERSIST-FX-VAT")));
            String functionalCurrency = platform.legalEntity(ADMIN, 1).currency();
            jdbc.update("UPDATE receivables_invoice SET currency = ? WHERE entity_id = 1 AND id = ?",
                    functionalCurrency, invoiceId);
            receivables.postInvoice(ADMIN, 1, invoiceId);
            jdbc.update("UPDATE receivables_invoice SET currency = 'USD' WHERE entity_id = 1 AND id = ?",
                    invoiceId);
            var risk = context.getBean(RiskService.class);
            assertEquals(new BigDecimal("96.00"), risk.exposure(VIEWER, 1, customerId, DATE).openArFunctional());
            var scenario = risk.runStress(ADMIN, 1, "PERSIST-FX-SCENARIO", DATE,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
            scenarioId = scenario.id();
            baseScore = scenario.baseScore();
            stressedScore = scenario.stressedScore();
        }
        try (var context = open()) {
            var risk = context.getBean(RiskService.class);
            var receivables = context.getBean(ReceivablesService.class);
            assertEquals(invoiceId, receivables.createManualInvoice(ADMIN, 1, "PERSIST-FX-INVOICE",
                    "PERSIST-FX-INVOICE-KEY", customerId, "USD", DATE, "DE",
                    java.util.List.of(new ManualInvoiceLineRequest(null, "Foreign-currency receivable",
                            BigDecimal.ONE, new BigDecimal("100.00"), "PERSIST-FX-VAT"))));
            assertEquals(new BigDecimal("96.00"), risk.exposure(VIEWER, 1, customerId, DATE).openArFunctional());
            assertEquals(new BigDecimal("9.60"),
                    risk.fxSensitivity(VIEWER, 1, DATE, new BigDecimal("10.00")).pnlSensitivity());
            var scenario = risk.scenario(VIEWER, 1, scenarioId);
            assertEquals(baseScore, scenario.baseScore());
            assertEquals(stressedScore, scenario.stressedScore());
            assertEquals(6, scenario.lines().size());
        }
    }

    /** Starts real named-module services and Flyway against this test's disposable file database. */
    private ConfigurableApplicationContext open(String... extraArguments) {
        String locations = Arrays.stream(new String[]{"", "crm/", "catalog/", "pricing/", "accounting/",
                "inventory/", "procurement/", "quotations/", "sales/", "fulfillment/", "receivables/",
                "payables/", "treasury/", "risk/"})
                .map(module -> "classpath:META-INF/kitchensink/" + module + "db/migration")
                .collect(Collectors.joining(","));
        var arguments = new java.util.ArrayList<>(java.util.List.of(
                "--spring.datasource.url=jdbc:h2:file:" + directory.resolve("risk"),
                "--spring.datasource.username=sa", "--spring.aop.proxy-target-class=false",
                "--spring.flyway.locations=" + locations, "--logging.level.root=WARN"));
        arguments.addAll(Arrays.asList(extraArguments));
        return new SpringApplicationBuilder(RiskTestApplication.class).web(WebApplicationType.NONE)
                .run(arguments.toArray(String[]::new));
    }
}
