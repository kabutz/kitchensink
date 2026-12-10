// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exercises concurrent allocations against the migrated database. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=jdbc:h2:mem:number_concurrency;DB_CLOSE_DELAY=-1"
})
class NumberSeriesConcurrencyTest {
    @Autowired
    PlatformService platform;
    @Autowired
    PlatformTransactionManager transactions;

    /**
     * Simultaneous distinct keys allocate unique values and identical keys allocate once.
     * @throws Exception if a worker fails or times out
     */
    @Test
    void concurrentRequestsAreSerializedAndIdempotent() throws Exception {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        platform.createNumberSeries(admin, 1, "CONCURRENT", "C-");
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> requests = new ArrayList<>();
        try (var executor = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 8; i++) {
                String key = "key-" + i;
                requests.add(executor.submit(() -> {
                    if (!start.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Start timed out");
                    }
                    return platform.allocateNumber(admin, 1, "CONCURRENT", key);
                }));
            }
            start.countDown();
            var results = new HashSet<String>();
            for (Future<String> request : requests) {
                results.add(request.get(15, TimeUnit.SECONDS));
            }
            assertEquals(8, results.size());
            for (int i = 1; i <= 8; i++) {
                assertTrue(results.contains("C-" + i));
            }
            CountDownLatch retryStart = new CountDownLatch(1);
            requests.clear();
            for (int i = 0; i < 8; i++) {
                requests.add(executor.submit(() -> {
                    if (!retryStart.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Start timed out");
                    }
                    return platform.allocateNumber(admin, 1, "CONCURRENT", "shared");
                }));
            }
            retryStart.countDown();
            for (Future<String> request : requests) {
                assertEquals("C-9", request.get(15, TimeUnit.SECONDS));
            }
        }
        assertEquals(10, platform.numberSeries(admin, 1).getFirst().nextValue());
        assertEquals(9, platform.searchAudit(admin, "Number allocated: CONCURRENT", 0, 100).entries().size());
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            assertEquals("C-10", platform.allocateNumber(admin, 1, "CONCURRENT", "rolled-back"));
            status.setRollbackOnly();
        });
        assertEquals(10, platform.numberSeries(admin, 1).getFirst().nextValue());
        assertEquals(9, platform.searchAudit(admin, "Number allocated: CONCURRENT", 0, 100).entries().size());
        assertEquals("C-10", platform.allocateNumber(admin, 1, "CONCURRENT", "after-rollback"));
    }

    /**
     * Concurrent overlapping periods cannot both be committed for one entity.
     * @throws Exception if a worker fails or times out
     */
    @Test
    void concurrentOverlappingPeriodsCannotBothSucceed() throws Exception {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            List<Future<Boolean>> results = new ArrayList<>();
            for (String name : List.of("First", "Second")) {
                results.add(executor.submit(() -> {
                    if (!start.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Start timed out");
                    }
                    try {
                        platform.createFiscalPeriod(admin, 1, name,
                                LocalDate.of(2028, 1, 1), LocalDate.of(2028, 12, 31));
                        return true;
                    } catch (IllegalArgumentException ex) {
                        assertEquals("Fiscal period overlaps an existing period.", ex.getMessage());
                        return false;
                    }
                }));
            }
            start.countDown();
            assertTrue(results.get(0).get(15, TimeUnit.SECONDS) ^ results.get(1).get(15, TimeUnit.SECONDS));
            assertEquals(1, platform.fiscalPeriods(admin, 1).size());
        }
    }

    /**
     * Concurrent duplicate membership changes produce one event and rollback restores access.
     * @throws Exception if a worker fails or times out
     */
    @Test
    void concurrentMembershipRevocationsAreIdempotent() throws Exception {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        platform.createLegalEntity(admin, "CONCURRENT-ACCESS", "Concurrent access", "EUR");
        long entity = platform.legalEntities(admin).stream().filter(e -> e.code().equals("CONCURRENT-ACCESS"))
                .findFirst().orElseThrow().id();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.setViewerEntityAccess(admin, entity, false);
            assertEquals(false, platform.viewerHasEntityAccess(admin, entity));
            status.setRollbackOnly();
        });
        assertTrue(platform.viewerHasEntityAccess(admin, entity));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            List<Future<?>> requests = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                requests.add(executor.submit(() -> {
                    if (!start.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Start timed out");
                    }
                    platform.setViewerEntityAccess(admin, entity, false);
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> request : requests) {
                request.get(15, TimeUnit.SECONDS);
            }
        }
        assertEquals(false, platform.viewerHasEntityAccess(admin, entity));
        assertEquals(1, platform.searchAudit(admin, "Viewer entity access revoked: " + entity, 0, 100).entries().size());
    }

    /**
     * Opposing simultaneous moves cannot create a cycle.
     * @throws Exception if a worker fails or times out
     */
    @Test
    void concurrentHierarchyMovesCannotCreateCycles() throws Exception {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        platform.createLegalEntity(admin, "CONCURRENT-UNIT", "Concurrent units", "EUR");
        long entity = platform.legalEntities(admin).stream().filter(e -> e.code().equals("CONCURRENT-UNIT"))
                .findFirst().orElseThrow().id();
        platform.createOrganizationUnit(admin, entity, "A", "A", null);
        platform.createOrganizationUnit(admin, entity, "B", "B", null);
        var units = platform.organizationUnits(admin, entity);
        long first = units.get(0).id();
        long second = units.get(1).id();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                long unit = i == 0 ? first : second;
                long parent = i == 0 ? second : first;
                results.add(executor.submit(() -> {
                    if (!start.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Start timed out");
                    }
                    try {
                        platform.moveOrganizationUnit(admin, entity, unit, parent);
                        return true;
                    } catch (IllegalArgumentException ex) {
                        assertEquals("A unit cannot be its own ancestor.", ex.getMessage());
                        return false;
                    }
                }));
            }
            start.countDown();
            assertTrue(results.get(0).get(15, TimeUnit.SECONDS) ^ results.get(1).get(15, TimeUnit.SECONDS));
        }
        assertEquals(1, platform.organizationUnits(admin, entity).stream().filter(u -> u.parentId() != null).count());
    }
}
