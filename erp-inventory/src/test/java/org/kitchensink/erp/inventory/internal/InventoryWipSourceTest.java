// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionAuthorization;
import org.kitchensink.erp.inventory.api.InventoryWipSourceClassification;
import org.kitchensink.erp.inventory.api.InventoryWipSourceResolution;
import org.kitchensink.erp.inventory.api.InventoryWipSourceVerifier;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exercises Inventory WIP source provenance, ordinary-return gating and transaction races. */
@SpringBootTest(classes = InventoryTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:inventory_wip_source_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration",
        "spring.aop.proxy-target-class=false"
})
class InventoryWipSourceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired InventoryService inventory;
    @Autowired CatalogService catalog;
    @Autowired PlatformService platform;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;

    private long entityId;
    private long warehouse;
    private long bin;
    private long bulkSku;
    private String suffix;
    private String familyCode;
    private String categoryCode;

    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        familyCode = "WIPF" + suffix;
        categoryCode = "WIPC" + suffix;
        String entityCode = "WIP-ENT-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "WIP source test " + suffix, "USD");
        entityId = platform.legalEntities(ADMIN).stream()
                .filter(row -> row.code().equals(entityCode)).findFirst().orElseThrow().id();
        catalog.createUnit(ADMIN, entityId, "EA", "Each", "COUNT", BigDecimal.ONE);
        catalog.createFamily(ADMIN, entityId, familyCode, "WIP source family " + suffix);
        catalog.createCategory(ADMIN, entityId, categoryCode, "WIP source category " + suffix, null);
        bulkSku = catalog.createProduct(ADMIN, entityId, "WIP-BULK-" + suffix, "WIP bulk product",
                familyCode, categoryCode, "EA", TrackingPolicy.BULK, null, null, null, null, null,
                Map.of());
        catalog.changeLifecycle(ADMIN, entityId, bulkSku, CatalogLifecycle.ACTIVE);
        warehouse = inventory.createWarehouse(ADMIN, entityId, "WIP-WH-" + suffix, "WIP warehouse", null);
        bin = inventory.createBin(ADMIN, entityId, warehouse, "WIP-BIN", "WIP bin");
    }

    @Test
    void issueAndReservationLinesStartVerifiedUnlinked() {
        receive("WIP-STOCK-" + suffix, "2");
        InventoryMovement issue = issue("WIP-ISS-" + suffix, "1");

        assertEquals(InventoryWipSourceClassification.VERIFIED_UNLINKED,
                sourceState(issue.id(), 1).classification());

        long reservation = inventory.reserve(ADMIN, entityId, "WIP-RSV-" + suffix, bulkSku,
                BigDecimal.ONE, "EA", DATE, null, null);
        long reservationMovement = inventory.fulfillReservation(ADMIN, entityId, reservation);
        assertEquals("RESERVATION", jdbc.queryForObject("SELECT source_type FROM inventory_movement "
                + "WHERE entity_id = ? AND id = ?", String.class, entityId, reservationMovement));
        assertEquals(InventoryWipSourceClassification.VERIFIED_UNLINKED,
                sourceState(reservationMovement, 1).classification());
        inventory.receiveReturn(ADMIN, entityId, "WIP-RSV-RET-" + suffix, reservationMovement, 1, bin,
                BigDecimal.ONE, DATE.plusDays(1), true, "Reservation issue returned");
    }

    @Test
    void dispositionAuthorizationEvidenceRequiresLinkedClassification() {
        var authorization = new InventoryWipDispositionAuthorization(
                InventoryWipSourceClassification.LINKED, 31, 11, 1, "RETURN", "a".repeat(64));

        assertEquals(31, authorization.workflowEventId());
        assertThrows(IllegalArgumentException.class, () -> new InventoryWipDispositionAuthorization(
                InventoryWipSourceClassification.UNKNOWN, 31, 11, 1, "RETURN", "a".repeat(64)));
    }

    @Test
    void legacyUnknownLineRejectsAnExactReturnRetryBeforeSavedResultLookup() {
        receive("WIP-LEG-STOCK-" + suffix, "1");
        InventoryMovement issue = issue("WIP-LEG-ISS-" + suffix, "1");
        String reference = "WIP-LEG-RET-" + suffix;
        long original = inventory.receiveReturn(ADMIN, entityId, reference, issue.id(), 1, bin,
                BigDecimal.ONE, DATE.plusDays(1), true, "Legacy retry");
        jdbc.update("DELETE FROM inventory_wip_disposition_state WHERE entity_id = ? "
                        + "AND issue_movement_id = ? AND issue_line_number = ?",
                entityId, issue.id(), 1);
        InventoryReturnEffects effectsBefore = returnEffects();

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> inventory.receiveReturn(ADMIN, entityId, reference, issue.id(), 1, bin,
                        BigDecimal.ONE, DATE.plusDays(1), true, "Legacy retry"));

        assertEquals("Ordinary returns require a verified unlinked issue line.", error.getMessage());
        assertEquals(InventoryWipSourceClassification.UNKNOWN, sourceState(issue.id(), 1).classification());
        assertEquals(original, inventory.searchMovements(ADMIN, entityId, reference, 0, 10)
                .entries().getFirst().id());
        assertEquals(effectsBefore, returnEffects());
    }

    @Test
    void linkIsIdempotentAndOrdinaryReturnRejectsTheLinkedLine() {
        receive("WIP-LINK-STOCK-" + suffix, "1");
        InventoryMovement issue = issue("WIP-LINK-ISS-" + suffix, "1");
        InventoryWipSourceResolution link = linkedSource(11, 21, 1, 31);
        InventoryService linkedInventory = serviceWith(verifier(link));
        int auditBefore = platform.audit(ADMIN).size();

        inTransaction(() -> linkedInventory.establishWipSourceLink(ADMIN, entityId, issue.id(), 1));
        int auditAfterFirstLink = platform.audit(ADMIN).size();
        inTransaction(() -> linkedInventory.establishWipSourceLink(ADMIN, entityId, issue.id(), 1));
        InventoryService conflictingInventory = serviceWith(verifier(linkedSource(12, 21, 1, 31)));
        assertThrows(IllegalArgumentException.class, () -> inTransaction(
                () -> conflictingInventory.establishWipSourceLink(ADMIN, entityId, issue.id(), 1)));

        assertEquals(link, sourceState(issue.id(), 1));
        assertEquals(auditBefore + 1, auditAfterFirstLink);
        assertEquals(auditAfterFirstLink, platform.audit(ADMIN).size());
        InventoryReturnEffects effectsBefore = returnEffects();
        assertThrows(IllegalArgumentException.class, () -> inventory.receiveReturn(ADMIN, entityId,
                "WIP-LINK-RET-" + suffix, issue.id(), 1, bin, BigDecimal.ONE,
                DATE.plusDays(1), true, "Linked source"));
        assertEquals(effectsBefore, returnEffects());
    }

    @Test
    void linkedLineRejectsAnExistingOrdinaryReturnRetryBeforeReturningItsSavedMovement() {
        receive("WIP-LREPLAY-STOCK-" + suffix, "1");
        InventoryMovement issue = issue("WIP-LREPLAY-ISS-" + suffix, "1");
        String reference = "WIP-LREPLAY-RET-" + suffix;
        long original = inventory.receiveReturn(ADMIN, entityId, reference, issue.id(), 1, bin,
                BigDecimal.ONE, DATE.plusDays(1), true, "Existing return");
        jdbc.update("UPDATE inventory_wip_disposition_state SET source_classification = 'LINKED', "
                        + "work_order_id = ?, production_run_id = ?, material_line_number = ?, workflow_event_id = ? "
                        + "WHERE entity_id = ? AND issue_movement_id = ? AND issue_line_number = ?",
                11L, 21L, 1, 31L, entityId, issue.id(), 1);
        InventoryReturnEffects effectsBefore = returnEffects();

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> inventory.receiveReturn(ADMIN, entityId, reference, issue.id(), 1, bin,
                        BigDecimal.ONE, DATE.plusDays(1), true, "Existing return"));

        assertEquals("Ordinary returns require a verified unlinked issue line.", error.getMessage());
        assertEquals(InventoryWipSourceClassification.LINKED, sourceState(issue.id(), 1).classification());
        assertEquals(original, inventory.searchMovements(ADMIN, entityId, reference, 0, 10)
                .entries().getFirst().id());
        assertEquals(effectsBefore, returnEffects());
    }

    @Test
    void linkRejectsSourcesWithCommittedReturnsAndFailsClosedWithoutVerifierEvidence() {
        receive("WIP-FAIL-STOCK-" + suffix, "1");
        InventoryMovement issue = issue("WIP-FAIL-ISS-" + suffix, "1");
        String reference = "WIP-FAIL-RET-" + suffix;
        inventory.receiveReturn(ADMIN, entityId, reference, issue.id(), 1, bin,
                BigDecimal.ONE, DATE.plusDays(1), true, "Already returned");
        InventoryService linkedInventory = serviceWith(verifier(linkedSource(11, 21, 1, 31)));
        InventoryReturnEffects effectsBeforeLink = returnEffects();
        assertThrows(IllegalArgumentException.class,
                () -> inTransaction(() -> linkedInventory.establishWipSourceLink(ADMIN, entityId, issue.id(), 1)));
        assertEquals(InventoryWipSourceClassification.VERIFIED_UNLINKED, sourceState(issue.id(), 1).classification());
        assertEquals(effectsBeforeLink, returnEffects());

        receive("WIP-NV-STK-" + suffix, "1");
        InventoryMovement unlinkedIssue = issue("WIP-NV-ISS-" + suffix, "1");
        InventoryReturnEffects effectsBeforeVerification = returnEffects();
        assertThrows(IllegalStateException.class,
                () -> inventory.establishWipSourceLink(ADMIN, entityId, unlinkedIssue.id(), 1));
        InventoryWipSourceVerifier throwingVerifier = new InventoryWipSourceVerifier() {
            @Override
            public InventoryWipSourceResolution resolveWipSourceLink(Actor actor, long id, long movementId,
                                                                      int lineNumber) {
                throw new IllegalStateException("Verifier unavailable");
            }

            @Override
            public InventoryWipDispositionAuthorization authorizeWipDisposition(Actor actor, long id,
                                                                                 long eventId, long movementId,
                                                                                 int lineNumber, String kind,
                                                                                 String requestHash) {
                return authorization(linkedSource(11, 21, 1, eventId), eventId, movementId, lineNumber,
                        kind, requestHash);
            }
        };
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> inTransaction(() -> serviceWith(throwingVerifier)
                        .establishWipSourceLink(ADMIN, entityId, unlinkedIssue.id(), 1)));
        assertEquals("Inventory WIP source verification failed.", error.getMessage());
        assertEquals(InventoryWipSourceClassification.VERIFIED_UNLINKED,
                sourceState(unlinkedIssue.id(), 1).classification());
        assertEquals(effectsBeforeVerification, returnEffects());
    }

    @Test
    void unknownVerifierResultIsRejectedAndLinkRollbackRemovesLegacyStateRow() {
        receive("WIP-RB-STK-" + suffix, "1");
        InventoryMovement issue = issue("WIP-ROLLBACK-ISS-" + suffix, "1");
        InventoryService unknownInventory = serviceWith(verifier(new InventoryWipSourceResolution(
                InventoryWipSourceClassification.UNKNOWN, null, null, null, null)));
        int auditBeforeUnknown = platform.audit(ADMIN).size();
        assertThrows(IllegalArgumentException.class,
                () -> inTransaction(() -> unknownInventory.establishWipSourceLink(ADMIN, entityId, issue.id(), 1)));
        assertEquals(auditBeforeUnknown, platform.audit(ADMIN).size());

        jdbc.update("DELETE FROM inventory_wip_disposition_state WHERE entity_id = ? "
                        + "AND issue_movement_id = ? AND issue_line_number = ?",
                entityId, issue.id(), 1);
        int auditBefore = platform.audit(ADMIN).size();
        InventoryService linkedInventory = serviceWith(verifier(linkedSource(11, 21, 1, 31)));
        TransactionTemplate transactions = new TransactionTemplate(transactionManager);
        assertThrows(IllegalStateException.class, () -> transactions.executeWithoutResult(status -> {
            linkedInventory.establishWipSourceLink(ADMIN, entityId, issue.id(), 1);
            throw new IllegalStateException("Rollback after link establishment");
        }));

        assertEquals(InventoryWipSourceClassification.UNKNOWN, sourceState(issue.id(), 1).classification());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_wip_disposition_state "
                + "WHERE entity_id = ? AND issue_movement_id = ? AND issue_line_number = ?",
                Integer.class, entityId, issue.id(), 1));
        assertEquals(auditBefore, platform.audit(ADMIN).size());
    }

    @Test
    void concurrentOrdinaryReturnAndWipLinkAllowOnlyOneOutcome() throws Exception {
        receive("WIP-RACE-STOCK-" + suffix, "1");
        InventoryMovement issue = issue("WIP-RACE-ISS-" + suffix, "1");
        InventoryService linkedInventory = serviceWith(verifier(linkedSource(11, 21, 1, 31)));
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var link = executor.submit(() -> tryEstablish(ready, start, linkedInventory, issue.id()));
            var receipt = executor.submit(() -> tryReturn(ready, start, issue.id()));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            boolean linkWon = link.get(10, TimeUnit.SECONDS);
            boolean returnWon = receipt.get(10, TimeUnit.SECONDS);

            assertFalse(linkWon == returnWon);
            assertEquals(linkWon ? "LINKED" : "VERIFIED_UNLINKED", jdbc.queryForObject(
                    "SELECT source_classification FROM inventory_wip_disposition_state WHERE entity_id = ? "
                            + "AND issue_movement_id = ? AND issue_line_number = ?", String.class,
                    entityId, issue.id(), 1));
            assertEquals(linkWon ? 0 : 1, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_return "
                    + "WHERE entity_id = ? AND issue_movement_id = ? AND issue_line_number = ?",
                    Integer.class, entityId, issue.id(), 1));
        }
    }

    private boolean tryEstablish(CountDownLatch ready, CountDownLatch start,
                                 InventoryService linkedInventory, long issueMovementId) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("WIP link race did not start.");
        }
        try {
            inTransaction(() -> linkedInventory.establishWipSourceLink(ADMIN, entityId, issueMovementId, 1));
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private boolean tryReturn(CountDownLatch ready, CountDownLatch start, long issueMovementId) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Ordinary return race did not start.");
        }
        try {
            inTransaction(() -> inventory.receiveReturn(ADMIN, entityId, "WIP-RACE-RET-" + suffix,
                    issueMovementId, 1, bin, BigDecimal.ONE, DATE.plusDays(1), true, "Concurrent return"));
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private void receive(String reference, String quantity) {
        long receipt = inventory.createReceipt(ADMIN, entityId, reference, bin, DATE, "WIP stock receipt",
                List.of(new StockItemRequest(bulkSku, new BigDecimal(quantity), "EA", new BigDecimal("4"),
                        null, null, List.of(), "WIP stock")));
        inventory.postReceipt(ADMIN, entityId, receipt);
    }

    private InventoryMovement issue(String reference, String quantity) {
        return inventory.issue(ADMIN, entityId, reference, bin, DATE, "WIP source issue",
                List.of(new StockItemRequest(bulkSku, new BigDecimal(quantity), "EA", BigDecimal.ZERO,
                        null, null, List.of(), "WIP source")));
    }

    private InventoryWipSourceResolution sourceState(long issueMovementId, int issueLineNumber) {
        return jdbc.query("SELECT source_classification, work_order_id, production_run_id, material_line_number, "
                        + "workflow_event_id FROM inventory_wip_disposition_state WHERE entity_id = ? "
                        + "AND issue_movement_id = ? AND issue_line_number = ?",
                (rs, row) -> new InventoryWipSourceResolution(
                        InventoryWipSourceClassification.valueOf(rs.getString("source_classification")),
                        rs.getObject("work_order_id", Long.class), rs.getObject("production_run_id", Long.class),
                        rs.getObject("material_line_number", Integer.class),
                        rs.getObject("workflow_event_id", Long.class)), entityId, issueMovementId, issueLineNumber)
                .stream().findFirst().orElseGet(() -> new InventoryWipSourceResolution(
                        InventoryWipSourceClassification.UNKNOWN, null, null, null, null));
    }

    private InventoryWipSourceResolution linkedSource(long workOrderId, long productionRunId,
                                                       int materialLineNumber, long workflowEventId) {
        return new InventoryWipSourceResolution(InventoryWipSourceClassification.LINKED, workOrderId,
                productionRunId, materialLineNumber, workflowEventId);
    }

    private InventoryWipSourceVerifier verifier(InventoryWipSourceResolution resolution) {
        return new InventoryWipSourceVerifier() {
            @Override
            public InventoryWipSourceResolution resolveWipSourceLink(Actor actor, long id, long movementId,
                                                                      int lineNumber) {
                return resolution;
            }

            @Override
            public InventoryWipDispositionAuthorization authorizeWipDisposition(Actor actor, long id,
                                                                                 long eventId, long movementId,
                                                                                 int lineNumber, String kind,
                                                                                 String requestHash) {
                return authorization(resolution, eventId, movementId, lineNumber, kind, requestHash);
            }
        };
    }

    private InventoryWipDispositionAuthorization authorization(InventoryWipSourceResolution resolution,
                                                                 long eventId, long movementId, int lineNumber,
                                                                 String kind, String requestHash) {
        return new InventoryWipDispositionAuthorization(resolution.classification(), eventId, movementId,
                lineNumber, kind, requestHash);
    }

    private InventoryService serviceWith(InventoryWipSourceVerifier verifier) {
        return new JdbcInventoryService(jdbc, platform, catalog, verifier);
    }

    private void inTransaction(Runnable work) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> work.run());
    }

    private record InventoryReturnEffects(int movements, int movementLines, int returns, int balances,
                                          int fifoLayers, int serialStates, int sourceStates,
                                          int documentHistory, int auditEvents) {}

    private InventoryReturnEffects returnEffects() {
        return new InventoryReturnEffects(
                count("inventory_movement"),
                count("inventory_movement_line"),
                count("inventory_return"),
                count("inventory_balance"),
                count("inventory_fifo_layer"),
                count("inventory_serial_state"),
                count("inventory_wip_disposition_state"),
                count("inventory_document_history"),
                platform.audit(ADMIN).size());
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE entity_id = ?", Integer.class, entityId);
    }
}