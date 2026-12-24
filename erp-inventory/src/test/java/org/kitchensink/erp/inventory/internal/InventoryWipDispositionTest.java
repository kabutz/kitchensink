// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryValuationCompleteness;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionAuthorization;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionEvent;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionKind;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionOutcome;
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

/** Verifies the shared Inventory-owned WIP disposition stream and its physical return effects. */
@SpringBootTest(classes = InventoryTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:inventory_wip_disposition_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration",
        "spring.aop.proxy-target-class=false"
})
class InventoryWipDispositionTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired InventoryService inventory;
    @Autowired CatalogService catalog;
    @Autowired PlatformService platform;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;

    private long entityId;
    private long bin;
    private long sku;
    private String suffix;
    private int referenceSequence;

    /** Creates an isolated EUR entity and a bulk SKU for the cost-allocation examples. */
    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        referenceSequence = 0;
        String entityCode = "WIP-DISP-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "WIP disposition test " + suffix, "EUR");
        entityId = platform.legalEntities(ADMIN).stream()
                .filter(row -> row.code().equals(entityCode)).findFirst().orElseThrow().id();
        catalog.createUnit(ADMIN, entityId, "EA", "Each", "COUNT", BigDecimal.ONE);
        String family = "WDF" + suffix;
        String category = "WDC" + suffix;
        catalog.createFamily(ADMIN, entityId, family, "WIP disposition family " + suffix);
        catalog.createCategory(ADMIN, entityId, category, "WIP disposition category " + suffix, null);
        sku = catalog.createProduct(ADMIN, entityId, "WDP" + suffix, "WIP disposition product",
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, sku, CatalogLifecycle.ACTIVE);
        long warehouse = inventory.createWarehouse(ADMIN, entityId, "WIP-WH", "WIP warehouse", null);
        bin = inventory.createBin(ADMIN, entityId, warehouse, "WIP-BIN", "WIP bin");
    }

    /** INV-014: production and WIP return events allocate one shared cents stream in either order. */
    @Test
    void productionAndReturnAllocateTheSharedSourceCostInEitherOrder() {
        InventoryMovement productionFirstIssue = issue("5", "10");
        InventoryService productionFirstService = linkedService(productionFirstIssue);
        InventoryWipDispositionEvent production = production(productionFirstService, 101,
                productionFirstIssue, "4", hash(101));
        InventoryWipDispositionEvent returned = wipReturn(productionFirstService, 102,
                productionFirstIssue, "1", true, hash(102));

        assertEquals(InventoryWipDispositionKind.PRODUCTION, production.kind());
        assertEquals(InventoryWipDispositionOutcome.ALLOCATED, production.outcome());
        assertEquals(new BigDecimal("40.00"), production.allocatedSourceCost());
        assertEquals(new BigDecimal("4.000000"), production.cumulativeQuantity());
        assertEquals(new BigDecimal("40.00"), production.cumulativeSourceCost());
        assertNull(production.movementId());
        assertEquals(1, production.sequence());
        assertEquals(InventoryWipDispositionKind.RETURN, returned.kind());
        assertEquals(InventoryWipDispositionOutcome.RESTOCKED, returned.outcome());
        assertEquals(new BigDecimal("10.00"), returned.allocatedSourceCost());
        assertEquals(new BigDecimal("5.000000"), returned.cumulativeQuantity());
        assertEquals(new BigDecimal("50.00"), returned.cumulativeSourceCost());
        assertNotNull(returned.movementId());
        assertEquals(new BigDecimal("10.00"), inventory.movement(ADMIN, entityId, returned.movementId())
                .lines().getFirst().extendedCost());
        assertEquals(new BigDecimal("10.00"), inventory.valuation(ADMIN, entityId, null).totalValue());

        InventoryMovement returnFirstIssue = issue("5", "10");
        InventoryService returnFirstService = linkedService(returnFirstIssue);
        InventoryWipDispositionEvent returnedFirst = wipReturn(returnFirstService, 103,
                returnFirstIssue, "1", true, hash(103));
        InventoryWipDispositionEvent producedSecond = production(returnFirstService, 104,
                returnFirstIssue, "4", hash(104));

        assertEquals(new BigDecimal("10.00"), returnedFirst.allocatedSourceCost());
        assertEquals(new BigDecimal("40.00"), producedSecond.allocatedSourceCost());
        assertEquals(1, returnedFirst.sequence());
        assertEquals(2, producedSecond.sequence());
        assertEquals(new BigDecimal("5.000000"), producedSecond.cumulativeQuantity());
        assertEquals(new BigDecimal("50.00"), producedSecond.cumulativeSourceCost());
        assertEquals(new BigDecimal("20.00"), inventory.valuation(ADMIN, entityId, null).totalValue());
    }

    /** INV-014: one persisted Workflow event can allocate distinct Inventory material lines independently. */
    @Test
    void oneWorkflowEventCanCoverMultipleInventorySourceLines() {
        InventoryMovement firstLine = issue("2", "0.005");
        InventoryMovement secondLine = issue("2", "0.005");
        InventoryService service = serviceWith(verifier());
        link(service, firstLine);
        link(service, secondLine);

        InventoryWipDispositionEvent first = production(service, 151, firstLine, "1", hash(151));
        InventoryWipDispositionEvent second = production(service, 151, secondLine, "1", hash(151));

        assertEquals(first.workflowEventId(), second.workflowEventId());
        assertEquals(1, first.sequence());
        assertEquals(1, second.sequence());
        assertEquals(new BigDecimal("0.01"), first.allocatedSourceCost());
        assertEquals(new BigDecimal("0.01"), second.allocatedSourceCost());
        assertEquals(1, countWipEvents(firstLine.id()));
        assertEquals(1, countWipEvents(secondLine.id()));
    }

    /** INV-VALUATION-HISTORY-04: restocked WIP material enters on-hand value on its physical return date. */
    @Test
    void dailyValuationIncludesRestockedWipReturnOnItsPhysicalDate() {
        InventoryMovement issue = issue("2", "10");
        InventoryService service = linkedService(issue);
        production(service, 601, issue, "1", hash(601));
        InventoryWipDispositionEvent returned = wipReturn(service, 602, issue, "1", true, hash(602));

        var series = inventory.valuationByDay(ADMIN, entityId, DATE, DATE.plusDays(1));

        assertEquals(InventoryValuationCompleteness.COMPLETE, series.completeness());
        assertEquals(InventoryWipDispositionOutcome.RESTOCKED, returned.outcome());
        assertEquals(new BigDecimal("0.00"), series.days().getFirst().value());
        assertEquals(new BigDecimal("10.00"), series.days().getLast().value());
    }

    /** INV-014: serial-tracked source material can only be disposed as one whole base unit. */
    @Test
    void serialProductionDispositionRequiresTheWholeSourceUnit() {
        InventoryMovement issue = serialIssue();
        InventoryService service = linkedService(issue);

        assertThrows(IllegalArgumentException.class,
                () -> production(service, 251, issue, "0.5", hash(251)));

        InventoryWipDispositionEvent event = production(service, 251, issue, "1", hash(251));
        assertEquals(new BigDecimal("1.000000"), event.quantity());
        assertEquals(new BigDecimal("0.01"), event.allocatedSourceCost());
        assertEquals(1, countWipEvents(issue.id()));
    }

    /** INV-014: zero-cent results persist, and scrap retains source cost but never creates stock value. */
    @Test
    void nonRestockableReturnRetainsSourceCostAndZeroCentEventsAreDurable() {
        InventoryMovement returnFirstIssue = issue("2", "0.005");
        InventoryService returnFirstService = linkedService(returnFirstIssue);
        int layersBeforeReturn = count("inventory_fifo_layer");
        InventoryWipDispositionEvent scrapped = wipReturn(returnFirstService, 201,
                returnFirstIssue, "1", false, hash(201));
        InventoryMovement scrapMovement = inventory.movement(ADMIN, entityId, scrapped.movementId());
        InventoryWipDispositionEvent zeroProduction = production(returnFirstService, 202,
                returnFirstIssue, "1", hash(202));

        assertEquals(InventoryWipDispositionOutcome.SCRAPPED, scrapped.outcome());
        assertEquals(new BigDecimal("0.01"), scrapped.allocatedSourceCost());
        assertEquals(new BigDecimal("0.00"), scrapMovement.lines().getFirst().extendedCost());
        assertEquals(layersBeforeReturn, count("inventory_fifo_layer"));
        assertEquals(new BigDecimal("0.00"), zeroProduction.allocatedSourceCost());
        assertEquals(2, count("inventory_wip_disposition_event"));
        assertEquals(new BigDecimal("2.000000"), zeroProduction.cumulativeQuantity());
        assertEquals(new BigDecimal("0.01"), zeroProduction.cumulativeSourceCost());

        InventoryMovement productionFirstIssue = issue("2", "0.005");
        InventoryService productionFirstService = linkedService(productionFirstIssue);
        InventoryWipDispositionEvent produced = production(productionFirstService, 203,
                productionFirstIssue, "1", hash(203));
        InventoryWipDispositionEvent zeroReturn = wipReturn(productionFirstService, 204,
                productionFirstIssue, "1", false, hash(204));

        assertEquals(new BigDecimal("0.01"), produced.allocatedSourceCost());
        assertEquals(new BigDecimal("0.00"), zeroReturn.allocatedSourceCost());
        assertEquals(InventoryWipDispositionOutcome.SCRAPPED, zeroReturn.outcome());
        assertEquals(new BigDecimal("0.00"), inventory.movement(ADMIN, entityId, zeroReturn.movementId())
                .lines().getFirst().extendedCost());
        assertEquals(2, countWipEvents(productionFirstIssue.id()));
        assertEquals(new BigDecimal("0.01"), zeroReturn.cumulativeSourceCost());
    }

    /** INV-014: authorized exact retries return durable evidence; changed payloads cannot reuse an event. */
    @Test
    void exactReplayReturnsSavedEvidenceAndChangedPayloadConflicts() {
        InventoryMovement issue = issue("5", "10");
        InventoryService service = linkedService(issue);
        InventoryWipDispositionEvent original = production(service, 301, issue, "2", hash(301));
        int auditsAfterFirst = platform.audit(ADMIN).size();
        int movementCountAfterFirst = count("inventory_movement");

        InventoryWipDispositionEvent replay = production(serviceWith(verifier()), 301,
                issue, "2", hash(301));

        assertEquals(original, replay);
        assertEquals(auditsAfterFirst, platform.audit(ADMIN).size());
        assertEquals(movementCountAfterFirst, count("inventory_movement"));
        assertEquals(1, count("inventory_wip_disposition_event"));
        assertThrows(IllegalArgumentException.class,
                () -> production(serviceWith(verifier()), 301, issue, "3", hash(302)));
        assertEquals(1, count("inventory_wip_disposition_event"));
        assertEquals(new BigDecimal("2.000000"), cumulativeQuantity(issue.id()));
        assertEquals(new BigDecimal("20.00"), cumulativeCost(issue.id()));
    }

    /** INV-014: a public event read reloads the durable evidence after an exact retry. */
    @Test
    void publicEventReadReloadsSavedEvidenceAfterExactReplay() {
        InventoryMovement issue = issue("5", "10");
        InventoryWipDispositionEvent original = production(linkedService(issue), 302,
                issue, "2", hash(302));

        InventoryWipDispositionEvent replay = production(serviceWith(verifier()), 302,
                issue, "2", hash(302));
        InventoryWipDispositionEvent reloaded = serviceWith(null).wipDispositionEvent(
                VIEWER, entityId, 302, issue.id(), 1);

        assertEquals(original, replay);
        assertEquals(original, reloaded);
        assertEquals(1, countWipEvents(issue.id()));
    }

    /** INV-014: a public event read rejects absent, foreign-entity and mismatched source identities. */
    @Test
    void publicEventReadRequiresExactEntityAndSourceIdentity() {
        InventoryMovement issue = issue("2", "1");
        InventoryService service = linkedService(issue);
        production(service, 303, issue, "1", hash(303));
        String foreignEntityCode = "WIP-FOR-" + suffix;
        platform.createLegalEntity(ADMIN, foreignEntityCode, "Foreign WIP read test " + suffix, "EUR");
        long foreignEntityId = platform.legalEntities(ADMIN).stream()
                .filter(row -> row.code().equals(foreignEntityCode)).findFirst().orElseThrow().id();

        assertThrows(IllegalArgumentException.class,
                () -> service.wipDispositionEvent(ADMIN, entityId, 304, issue.id(), 1));
        assertThrows(IllegalArgumentException.class,
                () -> service.wipDispositionEvent(ADMIN, entityId, 303, issue.id(), 2));
        assertThrows(IllegalArgumentException.class,
                () -> service.wipDispositionEvent(ADMIN, foreignEntityId, 303, issue.id(), 1));
    }

    /** INV-014: WIP return retries require fresh authorization and never duplicate their physical movement. */
    @Test
    void wipReturnReplayRequiresAuthorizationAndPreservesOneMovement() {
        InventoryMovement issue = issue("2", "1");
        InventoryService service = linkedService(issue);
        String reference = nextReturnReference();
        InventoryWipDispositionEvent original = wipReturn(service, 351, issue, reference,
                "1", true, hash(351));
        int movementCount = count("inventory_movement");
        int auditCount = platform.audit(ADMIN).size();

        assertThrows(IllegalStateException.class, () -> wipReturn(serviceWith(null), 351, issue,
                reference, "1", true, hash(351)));
        InventoryWipDispositionEvent replay = wipReturn(serviceWith(verifier()), 351, issue,
                reference, "1", true, hash(351));

        assertEquals(original, replay);
        assertEquals(movementCount, count("inventory_movement"));
        assertEquals(auditCount, platform.audit(ADMIN).size());
        assertThrows(IllegalArgumentException.class, () -> wipReturn(serviceWith(verifier()),
                351, issue, reference, "2", true, hash(352)));
        assertEquals(movementCount, count("inventory_movement"));
        assertEquals(1, countWipEvents(issue.id()));
    }

    /** INV-014: missing or failing Workflow authorization rejects even an exact saved-result replay. */
    @Test
    void missingOrFailingVerifierCannotReadOrAdvanceSavedDisposition() {
        InventoryMovement issue = issue("2", "1");
        InventoryService service = linkedService(issue);
        InventoryWipDispositionEvent original = production(service, 401, issue, "1", hash(401));
        int auditCount = platform.audit(ADMIN).size();

        IllegalStateException missing = assertThrows(IllegalStateException.class,
                () -> production(serviceWith(null), 401, issue, "1", hash(401)));
        assertEquals("Inventory WIP disposition verifier is not configured.", missing.getMessage());

        InventoryService rejectingService = serviceWith(verifierWith((actor, id, eventId, movementId, line,
                                                                       kind, requestHash) -> {
            throw new IllegalStateException("Workflow event is no longer authorized");
        }));
        IllegalStateException denied = assertThrows(IllegalStateException.class,
                () -> production(rejectingService, 401, issue, "1", hash(401)));

        assertEquals("Inventory WIP disposition verification failed.", denied.getMessage());
        assertEquals(1, count("inventory_wip_disposition_event"));
        assertEquals(new BigDecimal("1.000000"), cumulativeQuantity(issue.id()));
        assertEquals(new BigDecimal("1.00"), cumulativeCost(issue.id()));
        assertEquals(auditCount, platform.audit(ADMIN).size());
        assertEquals(InventoryWipDispositionOutcome.ALLOCATED, original.outcome());
    }

    /** INV-014: an oversized event and a non-administrator leave the source stream unchanged. */
    @Test
    void overdrawAndUnauthorizedCallsHaveNoDispositionEffects() {
        InventoryMovement issue = issue("2", "1");
        InventoryService service = linkedService(issue);
        int auditsBefore = platform.audit(ADMIN).size();

        assertThrows(IllegalArgumentException.class,
                () -> production(service, 501, issue, "3", hash(501)));
        assertThrows(SecurityException.class, () -> service.recordWipProductionDisposition(
                VIEWER, entityId, 502, issue.id(), 1, BigDecimal.ONE, hash(502)));

        assertEquals(0, count("inventory_wip_disposition_event"));
        assertEquals(BigDecimal.ZERO.setScale(6), cumulativeQuantity(issue.id()));
        assertEquals(BigDecimal.ZERO.setScale(2), cumulativeCost(issue.id()));
        assertEquals(auditsBefore, platform.audit(ADMIN).size());
    }

    /** INV-014: production and return serialize on the same line and conserve quantity and cents. */
    @Test
    void concurrentProductionAndReturnSerializeThroughTheSharedStream() throws Exception {
        InventoryMovement issue = issue("2", "0.005");
        InventoryService service = linkedService(issue);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var production = executor.submit(() -> concurrentEvent(ready, start,
                    () -> service.recordWipProductionDisposition(ADMIN, entityId, 601,
                            issue.id(), 1, BigDecimal.ONE, hash(601))));
            var returned = executor.submit(() -> concurrentEvent(ready, start,
                    () -> service.receiveWipLinkedReturn(ADMIN, entityId, "WD-RETURN-" + suffix,
                            602, issue.id(), 1, bin, BigDecimal.ONE, DATE.plusDays(1), false,
                            "Production scrap", hash(602))));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            InventoryWipDispositionEvent productionEvent = production.get(10, TimeUnit.SECONDS);
            InventoryWipDispositionEvent returnEvent = returned.get(10, TimeUnit.SECONDS);

            assertEquals(2, count("inventory_wip_disposition_event"));
            assertEquals(1, Math.min(productionEvent.sequence(), returnEvent.sequence()));
            assertEquals(2, Math.max(productionEvent.sequence(), returnEvent.sequence()));
            InventoryWipDispositionEvent lastEvent = productionEvent.sequence() > returnEvent.sequence()
                    ? productionEvent : returnEvent;
            assertEquals(new BigDecimal("2.000000"), lastEvent.cumulativeQuantity());
            assertEquals(new BigDecimal("0.01"), lastEvent.cumulativeSourceCost());
            assertEquals(new BigDecimal("0.01"), productionEvent.allocatedSourceCost()
                    .add(returnEvent.allocatedSourceCost()));
            assertEquals(new BigDecimal("0.01"), cumulativeCost(issue.id()));
        }
    }

    /** INV-014: WIP returns remain distinct from ordinary returns and do not break exact link retries. */
    @Test
    void linkedReturnAllowsExactLinkRetryButRejectsOrdinaryReturnReplay() {
        InventoryMovement issue = issue("2", "1");
        InventoryService service = linkedService(issue);
        String returnReference = nextReturnReference();
        InventoryWipDispositionEvent returned = wipReturn(service, 701, issue, returnReference,
                "1", true, hash(701));
        int movementsAfterReturn = count("inventory_movement");

        assertEquals(InventoryWipDispositionOutcome.RESTOCKED, returned.outcome());
        assertEquals(1, transaction(() -> {
            service.establishWipSourceLink(ADMIN, entityId, issue.id(), 1);
            return count("inventory_wip_disposition_event");
        }));
        assertThrows(IllegalArgumentException.class, () -> inventory.receiveReturn(ADMIN, entityId,
                returnReference, issue.id(), 1, bin, BigDecimal.ONE, DATE.plusDays(1),
                true, "WIP return"));
        assertEquals(movementsAfterReturn, count("inventory_movement"));
        assertEquals(1, count("inventory_wip_disposition_event"));
    }

    private InventoryWipDispositionEvent concurrentEvent(CountDownLatch ready, CountDownLatch start,
                                                            Supplier<InventoryWipDispositionEvent> work)
            throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent WIP disposition did not start.");
        }
        return transaction(work);
    }

    private InventoryWipDispositionEvent production(InventoryService service, long eventId,
                                                      InventoryMovement issue, String quantity, String requestHash) {
        return transaction(() -> service.recordWipProductionDisposition(ADMIN, entityId, eventId,
                issue.id(), 1, new BigDecimal(quantity), requestHash));
    }

    private InventoryWipDispositionEvent wipReturn(InventoryService service, long eventId,
                                                     InventoryMovement issue, String quantity,
                                                     boolean restockable, String requestHash) {
        return wipReturn(service, eventId, issue, nextReturnReference(), quantity, restockable, requestHash);
    }

    private InventoryWipDispositionEvent wipReturn(InventoryService service, long eventId,
                                                     InventoryMovement issue, String reference,
                                                     String quantity, boolean restockable, String requestHash) {
        return transaction(() -> service.receiveWipLinkedReturn(ADMIN, entityId,
                reference, eventId, issue.id(), 1,
                bin, new BigDecimal(quantity), DATE.plusDays(1), restockable, "WIP return", requestHash));
    }

    private String nextReturnReference() {
        return "WD-RETURN-" + suffix + "-" + (++referenceSequence);
    }

    private InventoryService linkedService(InventoryMovement issue) {
        InventoryService service = serviceWith(verifier());
        link(service, issue);
        return service;
    }

    private void link(InventoryService service, InventoryMovement issue) {
        transaction(() -> {
            service.establishWipSourceLink(ADMIN, entityId, issue.id(), 1);
            return null;
        });
    }

    private InventoryService serviceWith(InventoryWipSourceVerifier verifier) {
        return new JdbcInventoryService(jdbc, platform, catalog, verifier);
    }

    private InventoryWipSourceVerifier verifier() {
        return verifierWith((actor, id, eventId, movementId, line, kind, requestHash) ->
                new InventoryWipDispositionAuthorization(InventoryWipSourceClassification.LINKED,
                        eventId, movementId, line, kind, requestHash));
    }

    private InventoryWipSourceVerifier verifierWith(DispositionAuthorizer authorizer) {
        return new InventoryWipSourceVerifier() {
            @Override
            public InventoryWipSourceResolution resolveWipSourceLink(Actor actor, long id,
                                                                       long movementId, int line) {
                return new InventoryWipSourceResolution(InventoryWipSourceClassification.LINKED,
                        11L, 21L, 1, 31L);
            }

            @Override
            public InventoryWipDispositionAuthorization authorizeWipDisposition(Actor actor, long id,
                                                                                 long eventId, long movementId,
                                                                                 int line, String kind,
                                                                                 String requestHash) {
                return authorizer.authorize(actor, id, eventId, movementId, line, kind, requestHash);
            }
        };
    }

    private InventoryMovement issue(String quantity, String unitCost) {
        int sequence = ++referenceSequence;
        String receiptReference = "WD-RECEIPT-" + suffix + "-" + sequence;
        String issueReference = "WD-ISSUE-" + suffix + "-" + sequence;
        long receipt = inventory.createReceipt(ADMIN, entityId, receiptReference, bin, DATE,
                "WIP disposition test receipt", List.of(new StockItemRequest(sku,
                        new BigDecimal(quantity), "EA", new BigDecimal(unitCost), null, null,
                        List.of(), "WIP source stock")));
        inventory.postReceipt(ADMIN, entityId, receipt);
        return inventory.issue(ADMIN, entityId, issueReference, bin, DATE, "WIP disposition source",
                List.of(new StockItemRequest(sku, new BigDecimal(quantity), "EA", BigDecimal.ZERO,
                        null, null, List.of(), "WIP source issue")));
    }

    private InventoryMovement serialIssue() {
        String family = "WDSF" + suffix;
        String category = "WDSC" + suffix;
        String serialCode = "WDSERIAL" + suffix;
        catalog.createFamily(ADMIN, entityId, family, "WIP serial family " + suffix);
        catalog.createCategory(ADMIN, entityId, category, "WIP serial category " + suffix, null);
        long serialSku = catalog.createProduct(ADMIN, entityId, "WDS" + suffix, "WIP serial product",
                family, category, "EA", TrackingPolicy.SERIAL, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, serialSku, CatalogLifecycle.ACTIVE);
        long receipt = inventory.createReceipt(ADMIN, entityId, "WD-SERIAL-R" + suffix, bin, DATE,
                "WIP serial receipt", List.of(new StockItemRequest(serialSku, BigDecimal.ONE, "EA",
                        new BigDecimal("0.01"), null, null, List.of(serialCode), "WIP serial stock")));
        inventory.postReceipt(ADMIN, entityId, receipt);
        return inventory.issue(ADMIN, entityId, "WD-SERIAL-I" + suffix, bin, DATE,
                "WIP serial source", List.of(new StockItemRequest(serialSku, BigDecimal.ONE, "EA",
                        BigDecimal.ZERO, null, null, List.of(serialCode), "WIP serial issue")));
    }

    private <T> T transaction(Supplier<T> work) {
        return new TransactionTemplate(transactionManager).execute(status -> work.get());
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE entity_id = ?",
                Integer.class, entityId);
    }

    private BigDecimal cumulativeQuantity(long issueMovementId) {
        return jdbc.queryForObject("SELECT cumulative_quantity FROM inventory_wip_disposition_state "
                + "WHERE entity_id = ? AND issue_movement_id = ? AND issue_line_number = 1",
                BigDecimal.class, entityId, issueMovementId);
    }

    private BigDecimal cumulativeCost(long issueMovementId) {
        return jdbc.queryForObject("SELECT cumulative_source_cost FROM inventory_wip_disposition_state "
                + "WHERE entity_id = ? AND issue_movement_id = ? AND issue_line_number = 1",
                BigDecimal.class, entityId, issueMovementId);
    }

    private int countWipEvents(long issueMovementId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM inventory_wip_disposition_event "
                + "WHERE entity_id = ? AND issue_movement_id = ?", Integer.class, entityId, issueMovementId);
    }

    private static String hash(long eventId) {
        return "%064x".formatted(eventId);
    }

    @FunctionalInterface
    private interface DispositionAuthorizer {
        /** Returns the Workflow verifier's decision for one exact test command. */
        InventoryWipDispositionAuthorization authorize(Actor actor, long entityId, long eventId,
                                                        long issueMovementId, int issueLineNumber,
                                                        String kind, String requestHash);
    }
}