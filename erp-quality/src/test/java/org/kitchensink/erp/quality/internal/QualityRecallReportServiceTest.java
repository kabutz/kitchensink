// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.config.InventoryConfiguration;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.quality.api.QualityRecallEvidenceCompleteness;
import org.kitchensink.erp.quality.api.QualityRecallEvidenceProvider;
import org.kitchensink.erp.quality.api.QualityRecallEvidenceSnapshot;
import org.kitchensink.erp.quality.api.QualityRecallEvidenceSnapshot.DeliveredShipment;
import org.kitchensink.erp.quality.api.QualityRecallEvidenceSnapshot.GenealogyLink;
import org.kitchensink.erp.quality.api.QualityRecallEvidenceSnapshot.InventoryMovement;
import org.kitchensink.erp.quality.api.QualityRecallIdentityType;
import org.kitchensink.erp.quality.api.QualityRecallReport;
import org.kitchensink.erp.quality.api.QualityRecallReportService;
import org.kitchensink.erp.quality.api.QualityRecallReportStatus;
import org.kitchensink.erp.quality.api.QualityRecallRequest;
import org.kitchensink.erp.quality.api.QualityRecallSource;
import org.kitchensink.erp.quality.api.QualityRecallSourceIdentity;
import org.kitchensink.erp.quality.api.QualityRecallSourceSnapshot;
import org.kitchensink.erp.quality.config.QualityConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Verifies persisted Quality recall reports using a test-only source provider. */
@SpringBootTest(classes = QualityRecallReportServiceTest.TestApplication.class, properties = {
        "spring.datasource.type=org.springframework.jdbc.datasource.DriverManagerDataSource",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/quality/db/migration",
        "spring.aop.proxy-target-class=false"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class QualityRecallReportServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final Instant NOW = Instant.parse("2030-07-12T10:00:00Z");
    private static final LocalDate DATE = LocalDate.of(2030, 7, 12);
    private static final AtomicInteger RUN = new AtomicInteger();

    @TempDir
    static Path tempDir;

    @Autowired PlatformService platform;
    @Autowired QualityRecallReportService reports;
    @Autowired JdbcTemplate jdbc;
    @Autowired TestProvider provider;
    @Autowired AuditFailureSwitch auditFailure;

    private long entityId;
    private String suffix;

    /** Creates one report entity and resets the test-only evidence and audit controls. */
    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        provider.reset();
        auditFailure.failRecallAudit = false;
        auditFailure.calls.set(0);
        platform.createLegalEntity(ADMIN, "QREC-" + suffix, "Quality recall test " + suffix, "EUR");
        entityId = platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals("QREC-" + suffix))
                .findFirst().orElseThrow().id();
    }

    /** QLT-RECALL-CORE-01: saves every owner snapshot and returns that immutable evidence on reads/retries. */
    @Test
    void persistsEvidenceAndReturnsTheOriginalReportOnExactRetry() {
        QualityRecallRequest request = request(rootIdentity(), "Lot identity concern");
        QualityRecallReport created = reports.createReport(ADMIN, entityId, "REQ-" + suffix, request);

        assertEquals(QualityRecallReportStatus.COMPLETE, created.status());
        assertEquals(3, created.evidence().sources().size());
        assertEquals(1, created.evidence().genealogy().size());
        assertEquals(2, created.evidence().inventory().size());
        assertEquals(1, created.evidence().deliveries().size());
        assertEquals("delivery-token", created.evidence().sources().stream()
                .filter(source -> source.source() == QualityRecallSource.DELIVERED_SHIPMENT)
                .findFirst().orElseThrow().snapshotToken());
        int auditCount = auditCount();

        provider.incompleteInventory = true;
        QualityRecallReport retry = reports.createReport(ADMIN, entityId, "REQ-" + suffix, request);
        assertEquals(created, retry);
        assertEquals(1, provider.captures.get());
        assertEquals(auditCount, auditCount());
        assertEquals(created, reports.report(VIEWER, entityId, created.id()));
    }

    /** QLT-RECALL-CORE-02: incomplete source evidence is retained but never promoted to COMPLETE. */
    @Test
    void persistsIncompleteEvidenceWithoutClaimingCompleteness() {
        provider.incompleteInventory = true;
        QualityRecallReport report = reports.createReport(ADMIN, entityId, "REQ-" + suffix,
                request(rootIdentity(), "Incomplete source check"));

        assertEquals(QualityRecallReportStatus.INCOMPLETE, report.status());
        assertEquals(QualityRecallEvidenceCompleteness.INCOMPLETE, report.evidence().sources().stream()
                .filter(source -> source.source() == QualityRecallSource.INVENTORY)
                .findFirst().orElseThrow().completeness());
        assertEquals(report, reports.report(ADMIN, entityId, report.id()));
    }

    /** An unavailable owner source is retained as incomplete rather than interpreted as empty impact. */
    @Test
    void persistsUnavailableSourceAsIncompleteEvidence() {
        provider.unavailableInventory = true;
        QualityRecallReport report = reports.createReport(ADMIN, entityId, "REQ-" + suffix,
                request(rootIdentity(), "Unavailable source check"));

        assertEquals(QualityRecallReportStatus.INCOMPLETE, report.status());
        assertEquals(QualityRecallEvidenceCompleteness.UNAVAILABLE, report.evidence().sources().stream()
                .filter(source -> source.source() == QualityRecallSource.INVENTORY)
                .findFirst().orElseThrow().completeness());
        assertTrue(report.evidence().inventory().isEmpty());
    }

    /** Untraceable sources may retain returned rows, but those facts cannot make the report complete. */
    @Test
    void retainsPartialRowsFromUntraceableSource() {
        provider.untraceableInventory = true;
        QualityRecallReport report = reports.createReport(ADMIN, entityId, "REQ-" + suffix,
                request(rootIdentity(), "Untraceable source check"));

        assertEquals(QualityRecallReportStatus.INCOMPLETE, report.status());
        assertEquals(QualityRecallEvidenceCompleteness.UNTRACEABLE, report.evidence().sources().stream()
                .filter(source -> source.source() == QualityRecallSource.INVENTORY)
                .findFirst().orElseThrow().completeness());
        assertEquals(2, report.evidence().inventory().size());
    }

    /** Owner snapshots cannot include evidence after the cutoff requested by Quality. */
    @Test
    void rejectsFutureSourceCutoffBeforePersistenceOrAudit() {
        provider.futureCutoff = true;
        int auditCountBefore = auditCount();

        assertThrows(IllegalStateException.class, () -> reports.createReport(ADMIN, entityId, "REQ-" + suffix,
                request(rootIdentity(), "Future cutoff check")));

        assertEquals(0, count("quality_recall_report"));
        assertEquals(auditCountBefore, auditCount());
    }

    /** QLT-RECALL-CORE-04: changed key reuse fails before evidence, persistence or audit. */
    @Test
    void rejectsChangedRequestKeyReuseWithoutPartialRowsOrAudit() {
        QualityRecallRequest request = request(rootIdentity(), "Original reason");
        QualityRecallReport created = reports.createReport(ADMIN, entityId, "REQ-" + suffix, request);
        int auditCount = auditCount();
        int providerCalls = provider.captures.get();
        long reportRows = count("quality_recall_report");
        long sourceRows = count("quality_recall_report_source");

        assertThrows(IllegalArgumentException.class, () -> reports.createReport(ADMIN, entityId,
                "REQ-" + suffix, request(rootIdentity(), "Changed reason")));

        assertEquals(providerCalls, provider.captures.get());
        assertEquals(auditCount, auditCount());
        assertEquals(reportRows, count("quality_recall_report"));
        assertEquals(sourceRows, count("quality_recall_report_source"));
        assertEquals(created, reports.report(ADMIN, entityId, created.id()));
    }

    /** QLT-RECALL-CORE-05: audit failure rolls back the report and every evidence row. */
    @Test
    void auditFailureRollsBackReportAndEvidence() {
        auditFailure.failRecallAudit = true;
        int auditCountBefore = auditCount();

        assertThrows(IllegalStateException.class, () -> reports.createReport(ADMIN, entityId, "REQ-" + suffix,
                request(rootIdentity(), "Rollback check")));

        assertEquals(0, count("quality_recall_report"));
        assertEquals(0, count("quality_recall_report_source"));
        assertEquals(0, count("quality_recall_report_genealogy"));
        assertEquals(0, count("quality_recall_report_inventory"));
        assertEquals(0, count("quality_recall_report_delivery"));
        assertEquals(auditCountBefore, auditCount());
        assertEquals(1, auditFailure.calls.get());
    }

    /** QLT-RECALL-CORE-06: report commands are administrator-only; authorized viewers can read history. */
    @Test
    void enforcesWriteRoleAndEntityBoundReads() {
        assertThrows(SecurityException.class, () -> reports.createReport(VIEWER, entityId, "REQ-" + suffix,
                request(rootIdentity(), "Viewer cannot create")));
        assertEquals(0, provider.captures.get());
        QualityRecallReport created = reports.createReport(ADMIN, entityId, "REQ-" + suffix,
                request(rootIdentity(), "Admin report"));
        long otherEntity = createEntity("OTHER-" + suffix);

        assertThrows(IllegalArgumentException.class, () -> reports.report(ADMIN, otherEntity, created.id()));
        assertThrows(SecurityException.class, () -> reports.report(new Actor("unknown-viewer", Actor.Role.VIEWER),
                entityId, created.id()));
    }

    /** Provider evidence for a foreign entity is rejected before creating any report rows. */
    @Test
    void rejectsEvidenceFromAnotherEntity() {
        provider.foreignEntity = true;
        int auditCountBefore = auditCount();

        assertThrows(IllegalStateException.class, () -> reports.createReport(ADMIN, entityId, "REQ-" + suffix,
                request(rootIdentity(), "Foreign source evidence")));

        assertEquals(0, count("quality_recall_report"));
        assertEquals(0, count("quality_recall_report_source"));
        assertEquals(auditCountBefore, auditCount());
    }

    /** QLT-RECALL-CORE-07: stable search ordering, status filtering and bounded page metadata. */
    @Test
    void searchesWithLiteralTextAndStatusFilters() {
        reports.createReport(ADMIN, entityId, "REQ-A-" + suffix, request(rootIdentity(), "First finding"));
        provider.incompleteInventory = true;
        reports.createReport(ADMIN, entityId, "REQ-B-" + suffix, request(rootIdentity(), "Second finding"));

        var firstPage = reports.searchReports(ADMIN, entityId, "LOT/" + suffix, null, 0, 1);
        var secondPage = reports.searchReports(ADMIN, entityId, "LOT/" + suffix, null, 1, 1);
        var incomplete = reports.searchReports(ADMIN, entityId, null, QualityRecallReportStatus.INCOMPLETE, 0, 10);

        assertEquals(2, firstPage.total());
        assertEquals(1, firstPage.entries().size());
        assertTrue(firstPage.hasNext());
        assertFalse(secondPage.hasNext());
        assertTrue(firstPage.entries().getFirst().id() < secondPage.entries().getFirst().id());
        assertEquals(1, incomplete.total());
        assertEquals(QualityRecallReportStatus.INCOMPLETE, incomplete.entries().getFirst().status());
        assertThrows(IllegalArgumentException.class,
                () -> reports.searchReports(ADMIN, entityId, "x".repeat(101), null, 0, 10));
    }

    /** QLT-RECALL-CORE-08: immutable source rows survive reopening the file-backed H2 database. */
    @Test
    void reloadsPersistedReportFromFileDatabase() {
        QualityRecallReport created = reports.createReport(ADMIN, entityId, "REQ-" + suffix,
                request(rootIdentity(), "Persist across restart"));
        jdbc.execute("SHUTDOWN");

        QualityRecallReport reloaded = reports.report(ADMIN, entityId, created.id());

        assertEquals(created, reloaded);
        assertEquals(created.evidence().deliveries(), reloaded.evidence().deliveries());
    }

    private long createEntity(String code) {
        platform.createLegalEntity(ADMIN, code, "Quality recall test " + code, "EUR");
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow().id();
    }

    private QualityRecallRequest request(QualityRecallSourceIdentity identity, String reason) {
        return new QualityRecallRequest(identity, reason);
    }

    private QualityRecallSourceIdentity rootIdentity() {
        return new QualityRecallSourceIdentity(100 + RUN.get(), QualityRecallIdentityType.LOT,
                "LOT/" + suffix, null);
    }

    private long count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE entity_id = ?", Long.class, entityId);
    }

    private int auditCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit WHERE actor_id = ? "
                + "AND description LIKE 'Quality recall report %'", Integer.class, ADMIN.id());
    }

    @SpringBootConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @Import({PlatformConfiguration.class, CatalogConfiguration.class, InventoryConfiguration.class,
            QualityConfiguration.class, TestPorts.class})
    static class TestApplication {}

    /** Supplies only existing Quality dependencies and a controlled test provider/audit participant. */
    @TestConfiguration(proxyBeanMethods = false)
    static class TestPorts {
        @Bean ProcurementService testProcurementService() { return org.mockito.Mockito.mock(ProcurementService.class); }
        @Bean TestProvider testRecallEvidenceProvider() { return new TestProvider(); }
        @Bean AuditFailureSwitch recallAuditFailureSwitch() { return new AuditFailureSwitch(); }

        @Bean
        @Primary
        PlatformService auditedPlatformService(@Qualifier("platformService") PlatformService delegate,
                                               AuditFailureSwitch auditFailure) {
            return (PlatformService) Proxy.newProxyInstance(PlatformService.class.getClassLoader(),
                    new Class<?>[]{PlatformService.class}, (proxy, method, args) -> {
                        Object result;
                        try {
                            result = method.invoke(delegate, args);
                        } catch (InvocationTargetException exception) {
                            throw exception.getCause();
                        }
                        if ("recordAuditEvent".equals(method.getName()) && args != null && args.length == 2
                                && args[1] instanceof String message && message.startsWith("Quality recall report ")) {
                            auditFailure.calls.incrementAndGet();
                            if (auditFailure.failRecallAudit) {
                                throw new IllegalStateException("Quality recall report audit unavailable");
                            }
                        }
                        return result;
                    });
        }

        @Bean
        @Primary
        Clock fixedQualityClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    /** Returns deterministic, test-only evidence for all three required owner sources. */
    static class TestProvider implements QualityRecallEvidenceProvider {
        private final AtomicInteger captures = new AtomicInteger();
        private volatile boolean incompleteInventory;
        private volatile boolean unavailableInventory;
        private volatile boolean untraceableInventory;
        private volatile boolean futureCutoff;
        private volatile boolean foreignEntity;

        @Override
        public QualityRecallEvidenceSnapshot capture(Actor actor, long entityId,
                                                     QualityRecallSourceIdentity sourceIdentity, Instant asOf) {
            captures.incrementAndGet();
            String suffix = Integer.toString(RUN.get());
            long evidenceEntity = foreignEntity ? entityId + 1 : entityId;
            QualityRecallSourceIdentity outputIdentity = new QualityRecallSourceIdentity(200 + RUN.get(),
                    QualityRecallIdentityType.LOT, "FG-" + suffix, null);
            List<GenealogyLink> genealogy = new ArrayList<>();
            genealogy.add(genealogy(evidenceEntity, sourceIdentity, outputIdentity, 101, 102, asOf));
            List<InventoryMovement> inventory = unavailableInventory ? List.of() : List.of(
                    movement(evidenceEntity, 101, sourceIdentity, "ISSUE-" + suffix),
                    movement(evidenceEntity, 102, outputIdentity, "RECEIPT-" + suffix));
            List<DeliveredShipment> deliveries = List.of(new DeliveredShipment(evidenceEntity, 501,
                    "SHIP-" + suffix, 1, 601, "SO-" + suffix, 1, 701, "Fictional Customer", 102, 1,
                    outputIdentity, "FG-SKU-" + suffix, "Finished Good " + suffix, "EA", BigDecimal.ONE,
                    DATE, 801, asOf.minusSeconds(10), asOf, "Fictional Recipient", "PROOF-" + suffix,
                    "Delivered with signed proof"));
            Instant sourceAsOf = futureCutoff ? asOf.plusSeconds(1) : asOf;
            List<QualityRecallSourceSnapshot> sources = List.of(
                    source(QualityRecallSource.PRODUCTION_GENEALOGY, sourceAsOf,
                            QualityRecallEvidenceCompleteness.COMPLETE, genealogy.size(), null, "genealogy-token"),
                    source(QualityRecallSource.INVENTORY, sourceAsOf, unavailableInventory
                            ? QualityRecallEvidenceCompleteness.UNAVAILABLE : untraceableInventory
                            ? QualityRecallEvidenceCompleteness.UNTRACEABLE : incompleteInventory
                            ? QualityRecallEvidenceCompleteness.INCOMPLETE : QualityRecallEvidenceCompleteness.COMPLETE,
                            unavailableInventory ? 0 : incompleteInventory ? inventory.size() + 1 : inventory.size(),
                            unavailableInventory ? null : 103L, unavailableInventory ? null : "inventory-token"),
                    source(QualityRecallSource.DELIVERED_SHIPMENT, sourceAsOf,
                            QualityRecallEvidenceCompleteness.COMPLETE, deliveries.size(), 801L, "delivery-token"));
            return new QualityRecallEvidenceSnapshot(evidenceEntity, sources, genealogy, inventory, deliveries);
        }

        private static GenealogyLink genealogy(long entityId, QualityRecallSourceIdentity input,
                                               QualityRecallSourceIdentity output, long inputMovement,
                                               long outputMovement, Instant asOf) {
            return new GenealogyLink(entityId, 11, 21, inputMovement, 1, input,
                    new BigDecimal("2.00"), "EA", outputMovement, 1, output, BigDecimal.ONE, "EA",
                    asOf.minusSeconds(60), asOf);
        }

        private static InventoryMovement movement(long entityId, long movementId,
                                                  QualityRecallSourceIdentity identity, String reference) {
            return new InventoryMovement(entityId, movementId, reference, "RECEIPT", reference, DATE,
                    1, identity, "EA", BigDecimal.ONE, null, null, null);
        }

        private static QualityRecallSourceSnapshot source(QualityRecallSource source, Instant asOf,
                QualityRecallEvidenceCompleteness completeness, long total, Long highWaterMark, String token) {
            return new QualityRecallSourceSnapshot(source, token, asOf, asOf, highWaterMark, total, completeness);
        }

        private void reset() {
            captures.set(0);
            incompleteInventory = false;
            unavailableInventory = false;
            untraceableInventory = false;
            futureCutoff = false;
            foreignEntity = false;
        }
    }

    /** Controlled test-only failure after the Platform audit insert. */
    static class AuditFailureSwitch {
        private final AtomicInteger calls = new AtomicInteger();
        volatile boolean failRecallAudit;
    }

    /** Uses a disposable file-backed H2 database to validate restart behavior. */
    @DynamicPropertySource
    static void fileDatabase(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> "jdbc:h2:file:"
                + tempDir.resolve("quality-recall-report").toAbsolutePath());
    }
}