// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.CogsJournalSource;
import org.kitchensink.erp.accounting.api.CogsPeriod;
import org.kitchensink.erp.accounting.api.CogsPeriodAvailability;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryValuationCompleteness;
import org.kitchensink.erp.inventory.api.InventoryValuationSeries;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.quality.api.InspectionSamplingPolicy;
import org.kitchensink.erp.quality.api.QualityInspectionPlan;
import org.kitchensink.erp.quality.api.QualityInspectionPlanRequest;
import org.kitchensink.erp.quality.api.QualityInspectionPlanService;
import org.kitchensink.erp.quality.api.QualityInspectionResultRequest;
import org.kitchensink.erp.quality.api.QualityRecordDraft;
import org.kitchensink.erp.quality.api.QualityRecordStatus;
import org.kitchensink.erp.quality.api.QualityRecordType;
import org.kitchensink.erp.quality.api.QualityService;
import org.kitchensink.erp.reporting.api.InventoryTurnsReport;
import org.kitchensink.erp.reporting.api.InventoryTurnsStatus;
import org.kitchensink.erp.reporting.api.QualityDefectReport;
import org.kitchensink.erp.reporting.api.QualityDefectReportStatus;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/** Independently accepts Quality defect and Inventory Turns reports through owner APIs and live MVC routes. */
class QaReportingAcceptanceIT {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final LocalDate QUALITY_START = LocalDate.of(2026, 3, 27);
    private static final LocalDate QUALITY_END = LocalDate.of(2026, 3, 30);
    private static final LocalDate QUALITY_EMPTY_DATE = LocalDate.of(2026, 4, 1);
    private static final LocalDate TURNS_START = LocalDate.of(2040, 4, 1);
    private static final LocalDate TURNS_END = LocalDate.of(2040, 4, 30);
    private static final Instant QUALITY_GENERATED_AT = Instant.parse("2040-05-01T10:00:00Z");
    private static final MutableClock CLOCK = new MutableClock(Instant.parse("2026-03-26T22:59:58Z"));

    @Test
    void reconcilesQualityAndTurnsAcrossBoundariesEntitiesAndRepresentations(@TempDir Path temporary)
            throws Exception {
        try (ConfigurableApplicationContext context = startDatabase(temporary.resolve("qa-reporting"))) {
            PlatformService platform = context.getBean(PlatformService.class);
            long qualityEntity = createEntity(platform, "QA1527-QUALITY", "Quality report acceptance");
            long turnsEntity = createEntity(platform, "QA1527-TURNS", "Inventory turns acceptance");
            long emptyEntity = createEntity(platform, "QA1527-EMPTY", "Empty turns acceptance");
            platform.setEntityTimeZone(ADMIN, qualityEntity, BERLIN.getId());
            platform.setEntityTimeZone(ADMIN, turnsEntity, BERLIN.getId());

            QualityFixture qualityFixture = createQualityFixture(context, platform, qualityEntity);
            recordQualityScenario(context, qualityFixture, turnsEntity);
            ReportingService reporting = context.getBean(ReportingService.class);
            QualityDefectReport quality = reporting.qualityDefects(ADMIN, qualityEntity,
                    QUALITY_START, QUALITY_END);
            assertQualityWorkedExample(quality);
            assertThrows(SecurityException.class, () -> reporting.qualityDefects(VIEWER, qualityEntity,
                    QUALITY_START, QUALITY_END));
            QualityDefectReport qualityForOtherEntity = reporting.qualityDefects(ADMIN, turnsEntity,
                    QUALITY_START, QUALITY_END);
            assertEquals(1, qualityForOtherEntity.nonconformanceCases());
            assertEquals(0, qualityForOtherEntity.inspectedUnits());
            QualityDefectReport emptyQuality = reporting.qualityDefects(ADMIN, qualityEntity,
                    QUALITY_EMPTY_DATE, QUALITY_EMPTY_DATE);
            assertEquals(0, emptyQuality.nonconformanceCases());
            assertNull(emptyQuality.observedSampleDefectPercent());
            assertNull(emptyQuality.rejectedSampleRatePercent());
            assertEquals(Set.of(QualityDefectReportStatus.NO_INSPECTED_UNITS,
                    QualityDefectReportStatus.NO_TERMINAL_SAMPLE_DECISIONS,
                    QualityDefectReportStatus.NO_QUALITY_ACTIVITY), emptyQuality.statuses());

            TurnsFixture turnsFixture = createTurnsFixture(context, platform, turnsEntity);
            createOtherEntityInventory(context, qualityEntity, qualityFixture, platform);
            InventoryTurnsReport turns = reporting.inventoryTurns(ADMIN, turnsEntity, TURNS_START, TURNS_END);
            assertTurnsWorkedExample(turns);
            assertThrows(SecurityException.class, () -> reporting.inventoryTurns(VIEWER, turnsEntity,
                    TURNS_START, TURNS_END));
            assertCogsEvidence(context.getBean(AccountingService.class), context.getBean(InventoryService.class),
                    turnsFixture);

            AccountingService accounting = context.getBean(AccountingService.class);
            long emptyCogsAccount = accounting.createAccount(ADMIN, emptyEntity,
                    "QA1527-EMPTY-COGS", "Empty report COGS", AccountType.EXPENSE, null);
            accounting.mapAccount(ADMIN, emptyEntity, AccountRole.COGS, emptyCogsAccount);
            CogsPeriod availableZeroCogs = accounting.postedCogsByPeriod(ADMIN, emptyEntity,
                    TURNS_START, TURNS_END);
            assertEquals(CogsPeriodAvailability.AVAILABLE, availableZeroCogs.availability());
            assertMoney("0.00", availableZeroCogs.netAmount());
            InventoryTurnsReport emptyTurns = reporting.inventoryTurns(ADMIN, emptyEntity, TURNS_START, TURNS_END);
            assertEquals(Set.of(InventoryTurnsStatus.NO_INVENTORY_DENOMINATOR), emptyTurns.statuses());
            assertMoney("0.00", emptyTurns.postedCogs());
            assertMoney("0.00", emptyTurns.averageOnHandInventoryValue());
            assertNull(emptyTurns.onHandTurns());
            LocalDate coverageStartsOn = availableZeroCogs.coverageStartsOn();
            assertNotNull(coverageStartsOn);
            InventoryTurnsReport unavailableTurns = reporting.inventoryTurns(ADMIN, emptyEntity,
                    coverageStartsOn.minusDays(1), coverageStartsOn.minusDays(1));
            assertEquals(Set.of(InventoryTurnsStatus.UNAVAILABLE), unavailableTurns.statuses());
            assertNull(unavailableTurns.postedCogs());
            assertNull(unavailableTurns.onHandTurns());

            HttpClient browser = HttpClient.newBuilder().cookieHandler(new CookieManager())
                    .connectTimeout(Duration.ofSeconds(5)).build();
            URI base = URI.create("http://127.0.0.1:"
                    + context.getEnvironment().getProperty("local.server.port"));
            selectPersona(browser, base, "admin");
            selectEntity(browser, base, qualityEntity);
            assertQualityRepresentations(browser, base);
            selectEntity(browser, base, turnsEntity);
            assertTurnsRepresentations(browser, base);
        }
    }

    private static QualityFixture createQualityFixture(ConfigurableApplicationContext context,
            PlatformService platform, long entityId) {
        platform.createFiscalPeriod(ADMIN, entityId, "QA1527-FY26", LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 12, 31));
        InventoryService inventory = context.getBean(InventoryService.class);
        long skuId = createSku(context.getBean(CatalogService.class), entityId, "QA1527-QA-SKU");
        long warehouseId = inventory.createWarehouse(ADMIN, entityId, "QA1527-QA-WH", "Inspection source", null);
        long binId = inventory.createBin(ADMIN, entityId, warehouseId, "QA1527-QA-BIN", "Inspection stock");
        QualityInspectionPlanService plans = context.getBean(QualityInspectionPlanService.class);
        Map<String, Long> planIds = new java.util.LinkedHashMap<>();
        for (String key : List.of("A", "B", "C", "D", "E")) {
            long receiptId = inventory.createReceipt(ADMIN, entityId, "QA1527-RECEIPT-" + key, binId,
                    QUALITY_START.minusDays(3), "Posted stock for inspection " + key,
                    List.of(item(skuId, "10", "2.00", "Inspection lot " + key)));
            inventory.postReceipt(ADMIN, entityId, receiptId);
            QualityInspectionPlan plan = plans.openPlan(ADMIN, entityId, new QualityInspectionPlanRequest(
                    uuid("PLAN-" + key), receiptId, 1, new InspectionSamplingPolicy(5, 1, 2),
                    "QA1527-CRITERIA-" + key, "Five-unit receiving sample"));
            planIds.put(key, plan.id());
        }
        return new QualityFixture(entityId, skuId, binId, Map.copyOf(planIds));
    }

    private static void recordQualityScenario(ConfigurableApplicationContext context, QualityFixture fixture,
                                               long otherEntity) {
        QualityService quality = context.getBean(QualityService.class);
        QualityInspectionPlanService plans = context.getBean(QualityInspectionPlanService.class);
        Instant from = QUALITY_START.atStartOfDay(BERLIN).toInstant();
        Instant beforeExclusive = QUALITY_END.plusDays(1).atStartOfDay(BERLIN).toInstant();

        CLOCK.setInstant(from.minusSeconds(2));
        createNonconformance(quality, fixture.entityId(), "NC-OUTSIDE-BEFORE");
        recordResult(plans, fixture, "D", 3, 1, "D-PRIOR");

        CLOCK.setInstant(from);
        long openCase = createNonconformance(quality, fixture.entityId(), "NC-START");
        recordResult(plans, fixture, "A", 1, 1, "A-FIRST");
        recordResult(plans, fixture, "D", 5, 2, "D-FINAL");
        quality.createRecord(ADMIN, fixture.entityId(), new QualityRecordDraft(QualityRecordType.CAPA,
                "CAPA-IN-RANGE", "Corrective action linked to the first case", null, openCase, null,
                "qa-owner", QUALITY_END));

        CLOCK.setInstant(from.plusSeconds(30));
        long reviewCase = createNonconformance(quality, fixture.entityId(), "NC-UNDER-REVIEW");
        CLOCK.setInstant(from.plusSeconds(60));
        recordResult(plans, fixture, "A", 2, 2, "A-REJECT");
        recordResult(plans, fixture, "C", 2, 0, "C-IN-PROGRESS");

        CLOCK.setInstant(beforeExclusive.minusSeconds(2));
        long actionCase = createNonconformance(quality, fixture.entityId(), "NC-ACTION-REQUIRED");
        recordResult(plans, fixture, "B", 5, 1, "B-ACCEPT");
        CLOCK.setInstant(beforeExclusive.minusSeconds(1));
        createNonconformance(quality, fixture.entityId(), "NC-END-OPEN");
        CLOCK.setInstant(beforeExclusive);
        createNonconformance(quality, fixture.entityId(), "NC-OUTSIDE-AFTER");
        recordResult(plans, fixture, "E", 5, 0, "E-AFTER");

        CLOCK.setInstant(QUALITY_GENERATED_AT);
        quality.transition(ADMIN, fixture.entityId(), QualityRecordType.NONCONFORMANCE, reviewCase,
                QualityRecordStatus.UNDER_REVIEW, "Investigation opened");
        quality.transition(ADMIN, fixture.entityId(), QualityRecordType.NONCONFORMANCE, actionCase,
                QualityRecordStatus.UNDER_REVIEW, "Investigation opened");
        quality.transition(ADMIN, fixture.entityId(), QualityRecordType.NONCONFORMANCE, actionCase,
                QualityRecordStatus.ACTION_REQUIRED, "Corrective action required");

        CLOCK.setInstant(from.plusSeconds(10));
        createNonconformance(quality, otherEntity, "NC-OTHER-ENTITY");
        CLOCK.setInstant(QUALITY_GENERATED_AT);
    }

    private static void recordResult(QualityInspectionPlanService plans, QualityFixture fixture,
                                     String plan, int inspected, int defects, String key) {
        plans.recordResult(ADMIN, fixture.entityId(), fixture.planIds().get(plan),
                new QualityInspectionResultRequest(uuid("RESULT-" + key), inspected, defects,
                        "QA1527-EVIDENCE-" + key, "Cumulative receiving inspection"));
    }

    private static long createNonconformance(QualityService quality, long entityId, String reference) {
        return quality.createRecord(ADMIN, entityId, new QualityRecordDraft(QualityRecordType.NONCONFORMANCE,
                "QA1527-" + reference, "Observed supplier lot defect", "QA1527-RECEIVING", null,
                null, null, null));
    }

    private static TurnsFixture createTurnsFixture(ConfigurableApplicationContext context,
            PlatformService platform, long entityId) {
        platform.setEntityTimeZone(ADMIN, entityId, "UTC");
        platform.createFiscalPeriod(ADMIN, entityId, "QA1527-FY40", LocalDate.of(2040, 1, 1),
                LocalDate.of(2040, 12, 31));
        InventoryService inventory = context.getBean(InventoryService.class);
        AccountingService accounting = context.getBean(AccountingService.class);
        long skuId = createSku(context.getBean(CatalogService.class), entityId, "QA1527-TURN-SKU");
        long warehouseId = inventory.createWarehouse(ADMIN, entityId, "QA1527-TURN-WH", "Turns source", null);
        long binId = inventory.createBin(ADMIN, entityId, warehouseId, "QA1527-TURN-BIN", "On-hand stock");
        receive(inventory, entityId, skuId, binId, "QA1527-TURN-OPENING", TURNS_START, "200", "40.00");
        var issued = inventory.issue(ADMIN, entityId, "QA1527-TURN-ISSUE", binId,
                TURNS_START.plusDays(4), "Goods temporarily issued before customer return",
                List.of(item(skuId, "25", "0.00", "Returned units")));
        long returnMovement = inventory.receiveReturn(ADMIN, entityId, "QA1527-TURN-RETURN",
                issued.id(), 1, binId, new BigDecimal("25"), TURNS_START.plusDays(4), true,
                "Resalable units returned on the issue date");
        assertTrue(returnMovement > 0);
        receive(inventory, entityId, skuId, binId, "QA1527-TURN-RESTOCK", TURNS_START.plusDays(15),
                "50", "40.00");
        receive(inventory, entityId, skuId, binId, "QA1527-TURN-END", TURNS_END.plusDays(1),
                "10", "40.00");

        long cogsA = accounting.createAccount(ADMIN, entityId, "QA1527-COGS-A", "Original COGS mapping",
                AccountType.EXPENSE, null);
        long cogsB = accounting.createAccount(ADMIN, entityId, "QA1527-COGS-B", "Remapped COGS account",
                AccountType.EXPENSE, null);
        long inventoryAccount = accounting.createAccount(ADMIN, entityId, "QA1527-INV-GL",
                "Inventory return clearing", AccountType.ASSET, null);
        long offsetAccount = accounting.createAccount(ADMIN, entityId, "QA1527-COGS-OFFSET",
                "COGS source clearing", AccountType.LIABILITY, null);
        accounting.mapAccount(ADMIN, entityId, AccountRole.INVENTORY, inventoryAccount);
        accounting.mapAccount(ADMIN, entityId, AccountRole.COGS, cogsA);

        postCogs(accounting, entityId, "QA1527-COGS-OPEN", "QA1527-SHIPMENT", "SHIPMENT-OPEN",
                TURNS_START, cogsA, offsetAccount, "5000.00");
        accounting.postBalanced(ADMIN, entityId, "QA1527-COGS-RETURN", "CUSTOMER-RETURN-COGS",
                "RETURN-RESTOCK", TURNS_START.plusDays(9), "Returned goods restore inventory value", List.of(
                        line(inventoryAccount, "1000.00", "0.00", "Inventory restored on customer return"),
                        line(cogsA, "0.00", "1000.00", "Reverse returned goods cost")));
        accounting.mapAccount(ADMIN, entityId, AccountRole.COGS, cogsB);
        long remappedSource = postCogs(accounting, entityId, "QA1527-C-B-REVSRC",
                "QA1527-SHIPMENT", "SHIPMENT-REVERSAL-CASE", TURNS_START.plusDays(19), cogsB,
                offsetAccount, "1000.00");
        long reversal = accounting.reverseJournal(ADMIN, entityId, remappedSource,
                "QA1527-C-B-REV", TURNS_START.plusDays(21), "Correct the remapped source journal");
        long endCogs = postCogs(accounting, entityId, "QA1527-COGS-B-END", "QA1527-SHIPMENT",
                "SHIPMENT-END", TURNS_END, cogsB, offsetAccount, "500.00");
        postCogs(accounting, entityId, "QA1527-COGS-BEFORE", "QA1527-SHIPMENT", "OUTSIDE-BEFORE",
                TURNS_START.minusDays(1), cogsB, offsetAccount, "100.00");
        postCogs(accounting, entityId, "QA1527-COGS-AFTER", "QA1527-SHIPMENT", "OUTSIDE-AFTER",
                TURNS_END.plusDays(1), cogsB, offsetAccount, "200.00");
        return new TurnsFixture(entityId, cogsA, cogsB, remappedSource, reversal, endCogs);
    }

    private static void createOtherEntityInventory(ConfigurableApplicationContext context, long entityId,
                                                   QualityFixture fixture, PlatformService platform) {
        platform.createFiscalPeriod(ADMIN, entityId, "QA1527-OTHER-FY40", LocalDate.of(2040, 1, 1),
                LocalDate.of(2040, 12, 31));
        InventoryService inventory = context.getBean(InventoryService.class);
        receive(inventory, entityId, fixture.skuId(), fixture.binId(), "QA1527-OTHER-STOCK",
                TURNS_START, "100", "10000.00");
    }

    private static long postCogs(AccountingService accounting, long entityId, String reference, String sourceType,
            String sourceReference, LocalDate date, long cogsAccount, long offsetAccount, String amount) {
        return accounting.postBalanced(ADMIN, entityId, reference, sourceType, sourceReference, date,
                "Posted COGS acceptance source", List.of(
                        line(cogsAccount, amount, "0.00", "Posted cost of goods sold"),
                        line(offsetAccount, "0.00", amount, "Balanced COGS source")));
    }

    private static void assertCogsEvidence(AccountingService accounting, InventoryService inventory,
                                          TurnsFixture fixture) {
        CogsPeriod cogs = accounting.postedCogsByPeriod(ADMIN, fixture.entityId(), TURNS_START, TURNS_END);
        assertEquals(CogsPeriodAvailability.AVAILABLE, cogs.availability());
        assertMoney("4500.00", cogs.netAmount());
        assertEquals(5, cogs.journalSources().size());
        assertTrue(cogs.journalSources().stream().anyMatch(source -> source.accountId() == fixture.cogsA()
                && source.sourceType().equals("CUSTOMER-RETURN-COGS") && source.netAmount().signum() < 0));
        assertTrue(cogs.journalSources().stream().anyMatch(source -> source.accountId() == fixture.cogsB()
                && source.journalId() == fixture.remappedSource()));
        CogsJournalSource reversal = cogs.journalSources().stream()
                .filter(source -> source.reversalOfJournalId() != null).findFirst().orElseThrow();
        assertEquals(fixture.remappedSource(), reversal.reversalOfJournalId());
        assertEquals(fixture.reversal(), reversal.journalId());
        assertTrue(cogs.journalSources().stream().anyMatch(source -> source.journalId() == fixture.endCogs()
                && source.journalDate().equals(TURNS_END)));

        InventoryValuationSeries series = inventory.valuationByDay(ADMIN, fixture.entityId(), TURNS_START, TURNS_END);
        assertEquals(InventoryValuationCompleteness.COMPLETE, series.completeness());
        assertEquals(30, series.days().size());
        for (int day = 0; day < 30; day++) {
            assertMoney(day < 15 ? "8000.00" : "10000.00", series.days().get(day).value());
        }
    }


    private static void assertQualityWorkedExample(QualityDefectReport report) {
        assertEquals(4, report.nonconformanceCases());
        assertEquals(2, report.nonconformanceCasesByStatus().get(QualityRecordStatus.OPEN));
        assertEquals(1, report.nonconformanceCasesByStatus().get(QualityRecordStatus.UNDER_REVIEW));
        assertEquals(1, report.nonconformanceCasesByStatus().get(QualityRecordStatus.ACTION_REQUIRED));
        assertEquals(0, report.nonconformanceCasesByStatus().get(QualityRecordStatus.RESOLVED));
        assertEquals(0, report.nonconformanceCasesByStatus().get(QualityRecordStatus.CLOSED));
        assertEquals(11, report.inspectedUnits());
        assertEquals(4, report.observedDefects());
        assertMoney("36.36", report.observedSampleDefectPercent());
        assertEquals(3, report.terminalPlans());
        assertEquals(2, report.rejectedPlans());
        assertMoney("66.67", report.rejectedSampleRatePercent());
        assertEquals(QUALITY_START.atStartOfDay(BERLIN).toInstant(), report.fromInclusive());
        assertEquals(QUALITY_END.plusDays(1).atStartOfDay(BERLIN).toInstant(), report.beforeExclusive());
        assertEquals(BERLIN, report.timeZone());
        assertTrue(report.statuses().isEmpty());
    }

    private static void assertTurnsWorkedExample(InventoryTurnsReport report) {
        assertEquals(30, report.periodDays());
        assertMoney("4500.00", report.postedCogs());
        assertMoney("9000.00", report.averageOnHandInventoryValue());
        assertMoney("0.50", report.onHandTurns());
        assertEquals(Set.of(InventoryTurnsStatus.CALCULATED), report.statuses());
        assertEquals("EUR", report.entity().currency());
    }

    private static void assertQualityRepresentations(HttpClient browser, URI base) throws Exception {
        String query = "?startsOn=" + QUALITY_START + "&endsOn=" + QUALITY_END;
        HttpResponse<String> page = get(browser, base.resolve("/reporting/quality-defects" + query));
        HttpResponse<String> csv = get(browser, base.resolve("/reporting/quality-defects.csv" + query));
        HttpResponse<String> print = get(browser, base.resolve("/reporting/quality-defects/print" + query));
        assertEquals(200, page.statusCode());
        assertEquals(200, csv.statusCode());
        assertEquals(200, print.statusCode());
        assertTrue(csv.headers().firstValue("Content-Type").orElseThrow().startsWith("text/csv"));
        assertTrue(csv.headers().firstValue("Content-Disposition").orElseThrow().contains("quality-defects.csv"));
        for (String output : List.of(page.body(), csv.body(), print.body())) {
            assertTrue(output.contains("2026-03-27"));
            assertTrue(output.contains("2026-03-30"));
            assertTrue(output.contains("36.36"));
            assertTrue(output.contains("66.67"));
            assertFalse(output.contains("QA1527-NC-"));
        }
        assertTrue(page.body().contains("UNDER_REVIEW"));
        assertTrue(page.body().contains("ACTION_REQUIRED"));
        assertTrue(print.body().contains("UNDER_REVIEW"));
        assertTrue(print.body().contains("ACTION_REQUIRED"));
        assertTrue(csv.body().contains("casesUnderReviewAtSnapshot"));
    }

    private static void assertTurnsRepresentations(HttpClient browser, URI base) throws Exception {
        String query = "?startsOn=" + TURNS_START + "&endsOn=" + TURNS_END;
        HttpResponse<String> page = get(browser, base.resolve("/reporting/inventory-turns" + query));
        HttpResponse<String> csv = get(browser, base.resolve("/reporting/inventory-turns.csv" + query));
        HttpResponse<String> print = get(browser, base.resolve("/reporting/inventory-turns/print" + query));
        assertEquals(200, page.statusCode());
        assertEquals(200, csv.statusCode());
        assertEquals(200, print.statusCode());
        assertTrue(csv.headers().firstValue("Content-Type").orElseThrow().startsWith("text/csv"));
        assertTrue(csv.headers().firstValue("Content-Disposition").orElseThrow().contains("inventory-turns.csv"));
        for (String output : List.of(page.body(), csv.body(), print.body())) {
            assertTrue(output.contains("2040-04-01"));
            assertTrue(output.contains("2040-04-30"));
            assertTrue(output.contains("4500.00"));
            assertTrue(output.contains("9000.00"));
            assertTrue(output.contains("0.50"));
            assertTrue(output.contains("CALCULATED"));
        }
    }

    private static void selectPersona(HttpClient browser, URI base, String persona)
            throws IOException, InterruptedException {
        HttpResponse<String> home = get(browser, base);
        assertEquals(200, home.statusCode());
        HttpResponse<String> selected = post(browser, base.resolve("/persona"),
                "persona=" + encode(persona) + "&_csrf=" + encode(csrf(home.body())));
        assertEquals(302, selected.statusCode());
    }

    private static void selectEntity(HttpClient browser, URI base, long entityId)
            throws IOException, InterruptedException {
        HttpResponse<String> home = get(browser, base);
        assertEquals(200, home.statusCode());
        HttpResponse<String> selected = post(browser, base.resolve("/entity/select"),
                "id=" + entityId + "&_csrf=" + encode(csrf(home.body())));
        assertEquals(302, selected.statusCode());
    }

    private static String csrf(String html) {
        Matcher matcher = Pattern.compile("name=\"_csrf\"\\s+value=\"([^\"]+)\"").matcher(html);
        assertTrue(matcher.find(), "The application page did not render its session CSRF field.");
        return matcher.group(1);
    }

    private static HttpResponse<String> get(HttpClient browser, URI uri)
            throws IOException, InterruptedException {
        return browser.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> post(HttpClient browser, URI uri, String body)
            throws IOException, InterruptedException {
        return browser.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static long createEntity(PlatformService platform, String code, String name) {
        platform.createLegalEntity(ADMIN, code, name, "EUR");
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow().id();
    }

    private static long createSku(CatalogService catalog, long entityId, String code) {
        if (catalog.searchUnits(ADMIN, entityId, "EA", 0, 10).entries().isEmpty()) {
            catalog.createUnit(ADMIN, entityId, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        String family = code + "-FAMILY";
        String category = code + "-CATEGORY";
        catalog.createFamily(ADMIN, entityId, family, "Acceptance products");
        catalog.createCategory(ADMIN, entityId, category, "Acceptance products", null);
        long sku = catalog.createProduct(ADMIN, entityId, code, "QA reporting SKU", family, category,
                "EA", TrackingPolicy.BULK, ZERO, ZERO, ZERO, ZERO, "", Map.of());
        catalog.changeLifecycle(ADMIN, entityId, sku, CatalogLifecycle.ACTIVE);
        return sku;
    }


    private static StockItemRequest item(long skuId, String quantity, String unitCost, String memo) {
        return new StockItemRequest(skuId, new BigDecimal(quantity), "EA", new BigDecimal(unitCost),
                null, null, List.of(), memo);
    }

    private static void receive(InventoryService inventory, long entityId, long skuId, long binId,
            String reference, LocalDate date, String quantity, String unitCost) {
        long receipt = inventory.createReceipt(ADMIN, entityId, reference, binId, date,
                "QA reporting stock " + reference, List.of(item(skuId, quantity, unitCost, reference)));
        inventory.postReceipt(ADMIN, entityId, receipt);
    }

    private static JournalLineRequest line(long accountId, String debit, String credit, String memo) {
        return new JournalLineRequest(accountId, new BigDecimal(debit), new BigDecimal(credit), null, memo);
    }

    private static String uuid(String seed) {
        return UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8)).toString();
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private static ConfigurableApplicationContext startDatabase(Path database) throws ClassNotFoundException {
        String databaseUrl = "jdbc:h2:file:" + database.toAbsolutePath().normalize() + ";DB_CLOSE_ON_EXIT=FALSE";
        Class<?> application = Class.forName("org.kitchensink.erp.app.KitchenSinkApplication");
        return new SpringApplicationBuilder(application, AcceptanceClockConfiguration.class)
                .run("--spring.datasource.url=" + databaseUrl,
                        "--spring.datasource.username=sa",
                        "--spring.datasource.password=",
                        "--server.address=127.0.0.1",
                        "--server.port=0",
                        "--erp.demo.seed=false",
                        "--spring.main.banner-mode=off",
                        "--logging.level.root=ERROR");
    }

    @Configuration(proxyBeanMethods = false)
    static class AcceptanceClockConfiguration {
        @Bean
        static BeanFactoryPostProcessor selectAcceptanceClock() {
            return beanFactory -> {
                for (String name : beanFactory.getBeanNamesForType(Clock.class, true, false)) {
                    if (!name.equals("reportingClock") && beanFactory.containsBeanDefinition(name)) {
                        beanFactory.getBeanDefinition(name).setPrimary(false);
                    }
                }
            };
        }

        @Bean
        @Primary
        @Qualifier("reportingClock")
        Clock reportingClock() {
            return CLOCK;
        }
    }

    private record QualityFixture(long entityId, long skuId, long binId, Map<String, Long> planIds) {}

    private record TurnsFixture(long entityId, long cogsA, long cogsB, long remappedSource, long reversal,
                                long endCogs) {}

    private static final class MutableClock extends Clock {
        private final AtomicReference<Instant> instant;
        private final ZoneId zone;

        private MutableClock(Instant instant) {
            this(new AtomicReference<>(instant), ZoneOffset.UTC);
        }

        private MutableClock(AtomicReference<Instant> instant, ZoneId zone) {
            this.instant = instant;
            this.zone = zone;
        }

        private void setInstant(Instant value) {
            instant.set(value);
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId requestedZone) {
            return new MutableClock(instant, requestedZone);
        }

        @Override
        public Instant instant() {
            return instant.get();
        }
    }
}