// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.quality.api.QualityHistoryEvent;
import org.kitchensink.erp.quality.api.QualityRecord;
import org.kitchensink.erp.quality.api.QualityRecordDraft;
import org.kitchensink.erp.quality.api.QualityRecordStatus;
import org.kitchensink.erp.quality.api.QualityRecordType;
import org.kitchensink.erp.quality.api.QualityService;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;

/** Verifies persisted Quality history, state transitions, authorization, retries and file-backed reload. */
class QualityServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 1;
    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");

    @TempDir
    Path tempDir;

    private AnnotationConfigApplicationContext context;
    private JdbcTemplate jdbc;
    private PlatformService platform;
    private InventoryService inventory;
    private ProcurementService procurement;
    private QualityService service;
    private Path databaseFile;

    /** Opens a fresh file-backed Quality database for each behavioral test. */
    @BeforeEach
    void setUp() {
        databaseFile = tempDir.resolve("quality-history");
        openContext();
    }

    /** Closes the module context after each test. */
    @AfterEach
    void tearDown() {
        if (context != null) {
            context.close();
        }
    }

    /** QLT-NC-01: records nonconformance creation, exact retries and conflicting reference reuse. */
    @Test
    void persistsNonconformanceAndDoesNotDuplicateExactCreateRetries() {
        QualityRecordDraft draft = nonconformance(" nc-101 ", "RCPT-77", "  Seal failed on inspection  ");

        long id = service.createRecord(ADMIN, ENTITY_ID, draft);
        assertEquals(id, service.createRecord(ADMIN, ENTITY_ID, draft));

        QualityRecord record = service.record(ADMIN, ENTITY_ID, QualityRecordType.NONCONFORMANCE, id);
        assertEquals("NC-101", record.reference());
        assertEquals("Seal failed on inspection", record.description());
        assertEquals("RCPT-77", record.sourceReference());
        assertEquals(QualityRecordStatus.OPEN, record.status());
        assertEquals(NOW, record.createdAt());
        assertEquals(List.of(QualityRecordStatus.OPEN), service.history(ADMIN, ENTITY_ID,
                QualityRecordType.NONCONFORMANCE, id).stream().map(QualityHistoryEvent::toStatus).toList());
        assertThrows(IllegalArgumentException.class, () -> service.createRecord(ADMIN, ENTITY_ID,
                nonconformance("NC-101", "RCPT-77", "Changed payload")));
        assertEquals(1, count("quality_record"));
        assertEquals(1, count("quality_record_history"));
        verify(platform, times(1)).recordAuditEvent(ADMIN, "Quality NONCONFORMANCE NC-101 created");
    }

    /** QLT-NC-02: records allowed nonconformance investigation, action, resolution and closure transitions. */
    @Test
    void enforcesNonconformanceTransitionPathAndExactTransitionRetry() {
        long id = service.createRecord(ADMIN, ENTITY_ID,
                nonconformance("NC-LIFECYCLE", "INSP-16", "Cracked valve"));

        assertThrows(IllegalArgumentException.class, () -> service.transition(ADMIN, ENTITY_ID,
                QualityRecordType.NONCONFORMANCE, id, QualityRecordStatus.RESOLVED, "Skip investigation"));
        service.transition(ADMIN, ENTITY_ID, QualityRecordType.NONCONFORMANCE, id,
                QualityRecordStatus.UNDER_REVIEW, "Investigation started");
        service.transition(ADMIN, ENTITY_ID, QualityRecordType.NONCONFORMANCE, id,
                QualityRecordStatus.ACTION_REQUIRED, "Corrective action needed");
        service.transition(ADMIN, ENTITY_ID, QualityRecordType.NONCONFORMANCE, id,
                QualityRecordStatus.UNDER_REVIEW, "Action reviewed");
        service.transition(ADMIN, ENTITY_ID, QualityRecordType.NONCONFORMANCE, id,
                QualityRecordStatus.UNDER_REVIEW, "Action reviewed");
        service.transition(ADMIN, ENTITY_ID, QualityRecordType.NONCONFORMANCE, id,
                QualityRecordStatus.RESOLVED, "Evidence accepted");
        service.transition(ADMIN, ENTITY_ID, QualityRecordType.NONCONFORMANCE, id,
                QualityRecordStatus.CLOSED, "Case closed");

        List<QualityHistoryEvent> history = service.history(ADMIN, ENTITY_ID,
                QualityRecordType.NONCONFORMANCE, id);
        assertEquals(List.of(QualityRecordStatus.OPEN, QualityRecordStatus.UNDER_REVIEW,
                        QualityRecordStatus.ACTION_REQUIRED, QualityRecordStatus.UNDER_REVIEW,
                        QualityRecordStatus.RESOLVED, QualityRecordStatus.CLOSED),
                history.stream().map(QualityHistoryEvent::toStatus).toList());
        assertEquals(QualityRecordStatus.ACTION_REQUIRED, history.get(3).fromStatus());
        assertEquals(QualityRecordStatus.CLOSED,
                service.record(ADMIN, ENTITY_ID, QualityRecordType.NONCONFORMANCE, id).status());
    }

    /** QLT-CAPA-01: enforces CAPA parent ownership and records its full transition history once. */
    @Test
    void linksCapaToNonconformanceAndRejectsInvalidOrDuplicateTransitions() {
        long ncId = service.createRecord(ADMIN, ENTITY_ID,
                nonconformance("NC-102", "INSP-9", "Weld defect"));
        long capaId = service.createRecord(ADMIN, ENTITY_ID,
                capa("CAPA-102", ncId, "Rework procedure", "Alex", LocalDate.of(2027, 1, 15)));

        assertThrows(IllegalArgumentException.class, () -> service.createRecord(ADMIN, 2,
                capa("CAPA-FOREIGN", ncId, "Foreign parent", "Alex", LocalDate.of(2027, 1, 15))));
        assertThrows(IllegalArgumentException.class, () -> service.transition(ADMIN, ENTITY_ID,
                QualityRecordType.CAPA, capaId, QualityRecordStatus.VERIFIED, "Skip execution"));
        service.transition(ADMIN, ENTITY_ID, QualityRecordType.CAPA, capaId,
                QualityRecordStatus.IN_PROGRESS, "Action started");
        service.transition(ADMIN, ENTITY_ID, QualityRecordType.CAPA, capaId,
                QualityRecordStatus.COMPLETED, "Action finished");
        service.transition(ADMIN, ENTITY_ID, QualityRecordType.CAPA, capaId,
                QualityRecordStatus.VERIFIED, "Evidence verified");
        service.transition(ADMIN, ENTITY_ID, QualityRecordType.CAPA, capaId,
                QualityRecordStatus.VERIFIED, "Evidence verified");
        service.transition(ADMIN, ENTITY_ID, QualityRecordType.CAPA, capaId,
                QualityRecordStatus.CLOSED, "Action closed");

        QualityRecord capa = service.record(ADMIN, ENTITY_ID, QualityRecordType.CAPA, capaId);
        assertEquals(ncId, capa.parentNonconformanceId());
        assertEquals("Alex", capa.assignedTo());
        assertEquals(LocalDate.of(2027, 1, 15), capa.dueOn());
        assertEquals(QualityRecordStatus.CLOSED, capa.status());
        assertEquals(List.of(QualityRecordStatus.OPEN, QualityRecordStatus.IN_PROGRESS,
                        QualityRecordStatus.COMPLETED, QualityRecordStatus.VERIFIED, QualityRecordStatus.CLOSED),
                service.history(ADMIN, ENTITY_ID, QualityRecordType.CAPA, capaId).stream()
                        .map(QualityHistoryEvent::toStatus).toList());
    }

    /** QLT-SUPPLIER-01: preserves supplier complaint responses and searchable entity-scoped history. */
    @Test
    void recordsSupplierComplaintLifecycleAndPagedSearch() {
        QualityRecordDraft firstComplaint = complaint("SC-1", 9001, "PO-77", "Damaged incoming parts");
        when(procurement.supplierBlocked(ADMIN, ENTITY_ID, 9001L)).thenReturn(true);
        long complaintId = service.createRecord(ADMIN, ENTITY_ID, firstComplaint);
        service.createRecord(ADMIN, ENTITY_ID,
                complaint("SC-2", 9002, "PO-78", "Incorrect supplier label"));
        when(procurement.supplierBlocked(ADMIN, ENTITY_ID, 9001L))
                .thenThrow(new IllegalArgumentException("Supplier is no longer available"));
        assertEquals(complaintId, service.createRecord(ADMIN, ENTITY_ID, firstComplaint));
        service.transition(ADMIN, ENTITY_ID, QualityRecordType.SUPPLIER_COMPLAINT, complaintId,
                QualityRecordStatus.AWAITING_SUPPLIER, "Requested response");
        service.transition(ADMIN, ENTITY_ID, QualityRecordType.SUPPLIER_COMPLAINT, complaintId,
                QualityRecordStatus.SUPPLIER_RESPONDED, "Supplier sent findings");
        service.transition(ADMIN, ENTITY_ID, QualityRecordType.SUPPLIER_COMPLAINT, complaintId,
                QualityRecordStatus.RESOLVED, "Corrective action accepted");

        var page = service.search(ADMIN, ENTITY_ID, QualityRecordType.SUPPLIER_COMPLAINT,
                "PO", null, 0, 1);
        assertEquals(2, page.total());
        assertEquals(1, page.entries().size());
        assertTrue(page.hasNext());
        assertEquals(complaintId, page.entries().getFirst().id());
        assertEquals(9001, page.entries().getFirst().supplierId());
        assertEquals(List.of(QualityRecordStatus.OPEN, QualityRecordStatus.AWAITING_SUPPLIER,
                        QualityRecordStatus.SUPPLIER_RESPONDED, QualityRecordStatus.RESOLVED),
                service.history(ADMIN, ENTITY_ID, QualityRecordType.SUPPLIER_COMPLAINT, complaintId).stream()
                        .map(QualityHistoryEvent::toStatus).toList());
        assertThrows(IllegalArgumentException.class, () -> service.search(ADMIN, ENTITY_ID,
                QualityRecordType.SUPPLIER_COMPLAINT, "", QualityRecordStatus.VERIFIED, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> service.search(ADMIN, ENTITY_ID,
                QualityRecordType.SUPPLIER_COMPLAINT, "", null, -1, 10));
        when(procurement.supplierBlocked(ADMIN, ENTITY_ID, 9999L))
                .thenThrow(new IllegalArgumentException("Supplier not found in entity"));
        assertThrows(IllegalArgumentException.class, () -> service.createRecord(ADMIN, ENTITY_ID,
                complaint("SC-INVALID", 9999, "PO-99", "Unrecognized supplier")));
        assertEquals(2, count("quality_record"));
        verify(procurement, times(1)).supplierBlocked(ADMIN, ENTITY_ID, 9001L);
    }

    /** QLT-ACCESS-01: prevents cross-entity record reads and denies viewer writes. */
    @Test
    void enforcesEntityIsolationAndViewerWriteDenial() {
        long id = service.createRecord(ADMIN, ENTITY_ID,
                nonconformance("NC-103", "INSP-11", "Loose fitting"));

        assertThrows(IllegalArgumentException.class,
                () -> service.record(ADMIN, 2, QualityRecordType.NONCONFORMANCE, id));
        assertThrows(IllegalArgumentException.class,
                () -> service.history(ADMIN, 2, QualityRecordType.NONCONFORMANCE, id));
        assertEquals(0, service.search(ADMIN, 2, QualityRecordType.NONCONFORMANCE, "", null, 0, 10).total());
        assertEquals("NC-103", service.record(VIEWER, ENTITY_ID,
                QualityRecordType.NONCONFORMANCE, id).reference());
        assertThrows(SecurityException.class, () -> service.createRecord(VIEWER, ENTITY_ID,
                nonconformance("NC-104", "INSP-12", "Viewer cannot create")));
        assertThrows(SecurityException.class, () -> service.transition(VIEWER, ENTITY_ID,
                QualityRecordType.NONCONFORMANCE, id, QualityRecordStatus.UNDER_REVIEW, "Denied"));
        when(platform.legalEntity(VIEWER, 2)).thenThrow(new SecurityException("No entity membership"));
        assertThrows(SecurityException.class, () -> service.search(VIEWER, 2,
                QualityRecordType.NONCONFORMANCE, "", null, 0, 10));
    }

    /** QLT-ROLLBACK-01: audit failure rolls back the record and history so the same key can recover. */
    @Test
    void rollsBackCreationWhenSharedAuditFailsAndAllowsRetry() {
        QualityRecordDraft draft = nonconformance("NC-105", "INSP-13", "Missing fastener");
        doThrow(new IllegalStateException("Audit unavailable"))
                .when(platform).recordAuditEvent(any(Actor.class), anyString());

        assertThrows(IllegalStateException.class, () -> service.createRecord(ADMIN, ENTITY_ID, draft));

        assertEquals(0, count("quality_record"));
        assertEquals(0, count("quality_record_history"));
        doNothing().when(platform).recordAuditEvent(any(Actor.class), anyString());
        long recoveredId = service.createRecord(ADMIN, ENTITY_ID, draft);
        assertEquals(QualityRecordStatus.OPEN,
                service.record(ADMIN, ENTITY_ID, QualityRecordType.NONCONFORMANCE, recoveredId).status());
        assertEquals(1, count("quality_record"));
        assertEquals(1, count("quality_record_history"));

        doThrow(new IllegalStateException("Audit unavailable"))
                .when(platform).recordAuditEvent(any(Actor.class), anyString());
        assertThrows(IllegalStateException.class, () -> service.transition(ADMIN, ENTITY_ID,
                QualityRecordType.NONCONFORMANCE, recoveredId, QualityRecordStatus.UNDER_REVIEW, "Investigated"));
        assertEquals(QualityRecordStatus.OPEN,
                service.record(ADMIN, ENTITY_ID, QualityRecordType.NONCONFORMANCE, recoveredId).status());
        assertEquals(1, count("quality_record_history"));
        doNothing().when(platform).recordAuditEvent(any(Actor.class), anyString());
        service.transition(ADMIN, ENTITY_ID, QualityRecordType.NONCONFORMANCE,
                recoveredId, QualityRecordStatus.UNDER_REVIEW, "Investigated");
        assertEquals(2, count("quality_record_history"));
    }

    /** QLT-RETRY-01: concurrent exact create retries serialize to one record, history and audit event. */
    @Test
    void serializesConcurrentExactCreateRetries() throws Exception {
        QualityRecordDraft draft = nonconformance("NC-CONCURRENT", "INSP-15", "Cracked housing");
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Long> first = executor.submit(() -> createWhenReleased(ready, start, draft));
            Future<Long> second = executor.submit(() -> createWhenReleased(ready, start, draft));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertEquals(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }

        assertEquals(1, count("quality_record"));
        assertEquals(1, count("quality_record_history"));
        verify(platform, times(1)).recordAuditEvent(ADMIN, "Quality NONCONFORMANCE NC-CONCURRENT created");
    }

    /** QLT-PERSIST-01: record and status history survive closing and reopening a file-backed database context. */
    @Test
    void reloadsSupplierComplaintAndHistoryAfterContextRestart() {
        long id = service.createRecord(ADMIN, ENTITY_ID,
                complaint("SC-RESTART", 9003, "PO-88", "Packaging defect"));
        service.transition(ADMIN, ENTITY_ID, QualityRecordType.SUPPLIER_COMPLAINT, id,
                QualityRecordStatus.AWAITING_SUPPLIER, "Response requested");
        context.close();

        openContext();

        QualityRecord reloaded = service.record(ADMIN, ENTITY_ID, QualityRecordType.SUPPLIER_COMPLAINT, id);
        assertEquals(QualityRecordStatus.AWAITING_SUPPLIER, reloaded.status());
        assertEquals("PO-88", reloaded.sourceReference());
        assertEquals(List.of(QualityRecordStatus.OPEN, QualityRecordStatus.AWAITING_SUPPLIER),
                service.history(ADMIN, ENTITY_ID, QualityRecordType.SUPPLIER_COMPLAINT, id).stream()
                        .map(QualityHistoryEvent::toStatus).toList());
    }

    /** QLT-CONTRACT-01: rejects malformed record categories, relationships, and bounded fields. */
    @Test
    void rejectsInvalidDraftShapesAndHistoryNotes() {
        assertThrows(IllegalArgumentException.class, () -> new QualityRecordDraft(
                QualityRecordType.NONCONFORMANCE, "BAD REF", "Description", null, null, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> new QualityRecordDraft(
                QualityRecordType.CAPA, "CAPA-1", "Description", null, 1L, null, " ",
                LocalDate.of(2027, 1, 1)));
        assertThrows(IllegalArgumentException.class, () -> new QualityRecordDraft(
                QualityRecordType.SUPPLIER_COMPLAINT, "SC-1", "Description", null, null, 0L, null, null));
        long id = service.createRecord(ADMIN, ENTITY_ID,
                nonconformance("NC-106", "INSP-14", "Bent bracket"));
        assertThrows(IllegalArgumentException.class, () -> service.transition(ADMIN, ENTITY_ID,
                QualityRecordType.NONCONFORMANCE, id, QualityRecordStatus.UNDER_REVIEW, " "));
        assertThrows(IllegalArgumentException.class, () -> service.transition(ADMIN, ENTITY_ID,
                QualityRecordType.NONCONFORMANCE, id, QualityRecordStatus.UNDER_REVIEW, "x".repeat(241)));
    }

    /** QLT-SCHEMA-01: database constraints preserve type-specific status, supplier and history ownership. */
    @Test
    void rejectsTypeMismatchedStatusesSupplierIdsAndHistoryLinksInDatabase() {
        long nonconformanceId = service.createRecord(ADMIN, ENTITY_ID,
                nonconformance("NC-SCHEMA", "INSP-17", "Damaged control"));

        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "UPDATE quality_record SET status = ? WHERE entity_id = ? AND id = ?",
                QualityRecordStatus.VERIFIED.name(), ENTITY_ID, nonconformanceId));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("INSERT INTO quality_record_history "
                        + "(entity_id, record_type, record_id, from_status, to_status, note, changed_by, changed_at) "
                        + "VALUES (?, ?, ?, NULL, ?, ?, ?, ?)",
                ENTITY_ID, QualityRecordType.CAPA.name(), nonconformanceId, QualityRecordStatus.OPEN.name(),
                "Wrong record type", ADMIN.id(), Timestamp.from(NOW)));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("INSERT INTO quality_record "
                        + "(entity_id, record_type, reference, description, status, created_by, created_at, updated_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                ENTITY_ID, QualityRecordType.SUPPLIER_COMPLAINT.name(), "SC-NULL", "Missing supplier",
                QualityRecordStatus.OPEN.name(), ADMIN.id(), Timestamp.from(NOW), Timestamp.from(NOW)));

        assertEquals(QualityRecordStatus.OPEN, service.record(ADMIN, ENTITY_ID,
                QualityRecordType.NONCONFORMANCE, nonconformanceId).status());
        assertEquals(1, count("quality_record_history"));
    }

    private void openContext() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:file:" + databaseFile.toAbsolutePath(), "sa", "");
        jdbc = new JdbcTemplate(dataSource);
        Flyway.configure().dataSource(dataSource)
                .locations("classpath:META-INF/kitchensink/db/migration",
                        "classpath:META-INF/kitchensink/quality/db/migration").load().migrate();
        jdbc.update("MERGE INTO legal_entity (id, code, name, currency) KEY (id) VALUES (?, ?, ?, ?)",
                2L, "KS-USD", "KitchenSink US Ltd.", "USD");

        platform = mock(PlatformService.class);
        when(platform.legalEntity(any(Actor.class), anyLong())).thenReturn(null);
        inventory = mock(InventoryService.class);
        procurement = mock(ProcurementService.class);
        when(procurement.supplierBlocked(any(Actor.class), anyLong(), anyLong())).thenReturn(false);
        context = new AnnotationConfigApplicationContext();
        context.registerBean(JdbcTemplate.class, () -> jdbc);
        context.registerBean(PlatformService.class, () -> platform);
        context.registerBean(InventoryService.class, () -> inventory);
        context.registerBean(ProcurementService.class, () -> procurement);
        context.registerBean(Clock.class, () -> Clock.fixed(NOW, ZoneOffset.UTC));
        context.registerBean(PlatformTransactionManager.class, () -> new JdbcTransactionManager(dataSource));
        context.register(org.kitchensink.erp.quality.config.QualityConfiguration.class);
        context.refresh();
        service = context.getBean(QualityService.class);
    }

    private long count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
    }

    private long createWhenReleased(CountDownLatch ready, CountDownLatch start, QualityRecordDraft draft)
            throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent Quality retry was not released.");
        }
        return service.createRecord(ADMIN, ENTITY_ID, draft);
    }

    private static QualityRecordDraft nonconformance(String reference, String sourceReference, String description) {
        return new QualityRecordDraft(QualityRecordType.NONCONFORMANCE, reference, description,
                sourceReference, null, null, null, null);
    }

    private static QualityRecordDraft capa(String reference, long parentId, String description,
                                           String assignedTo, LocalDate dueOn) {
        return new QualityRecordDraft(QualityRecordType.CAPA, reference, description,
                null, parentId, null, assignedTo, dueOn);
    }

    private static QualityRecordDraft complaint(String reference, long supplierId, String sourceReference,
                                                String description) {
        return new QualityRecordDraft(QualityRecordType.SUPPLIER_COMPLAINT, reference, description,
                sourceReference, null, supplierId, null, null);
    }
}