// SPDX-License-Identifier: AGPL-3.0-or-later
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
     * Concurrent sample requests produce one fixture and return the same entity.
     * @throws Exception if a worker fails or times out
     */
    @Test
    void concurrentPlatformSampleRequestsAreIdempotent() throws Exception {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            List<Future<Long>> requests = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                requests.add(executor.submit(() -> {
                    if (!start.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Start timed out");
                    }
                    return platform.createPlatformSample(admin);
                }));
            }
            start.countDown();
            long first = requests.getFirst().get(15, TimeUnit.SECONDS);
            assertEquals(first, requests.getLast().get(15, TimeUnit.SECONDS));
            assertEquals(2, platform.locations(admin, first).size());
            assertEquals(1, platform.searchAudit(admin, "Platform sample created for entity " + first, 0, 10).entries().size());
        }
    }

    /**
     * Promotion and viewer membership changes serialize on the target persona.
     * @throws Exception if a worker fails or times out
     */
    @Test
    void promotionAndMembershipChangeSerialize() throws Exception {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        platform.createLegalEntity(admin, "CONCURRENT-ROLE", "Concurrent role", "EUR");
        long entity = platform.legalEntities(admin).stream().filter(e -> e.code().equals("CONCURRENT-ROLE"))
                .findFirst().orElseThrow().id();
        platform.createLocalPersona(admin, "concurrent-role", "Concurrent role", Actor.Role.VIEWER);
        platform.setPersonaEntityAccess(admin, entity, "concurrent-role", true);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Future<?> promotion = executor.submit(() -> {
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Start timed out");
                }
                platform.setLocalPersonaRole(admin, "concurrent-role", Actor.Role.ADMIN);
                return null;
            });
            Future<Boolean> revocation = executor.submit(() -> {
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Start timed out");
                }
                try {
                    platform.setPersonaEntityAccess(admin, entity, "concurrent-role", false);
                    return true;
                } catch (IllegalArgumentException ex) {
                    assertEquals("Choose a viewer persona.", ex.getMessage());
                    return false;
                }
            });
            start.countDown();
            promotion.get(15, TimeUnit.SECONDS);
            boolean revoked = revocation.get(15, TimeUnit.SECONDS);
            assertEquals(Actor.Role.ADMIN, platform.localActor("concurrent-role").role());
            platform.setLocalPersonaRole(admin, "concurrent-role", Actor.Role.VIEWER);
            assertEquals(!revoked, platform.personaHasEntityAccess(admin, entity, "concurrent-role"));
        }
    }

    /**
     * Closing a period waits until an in-flight guarded transaction completes.
     * @throws Exception if a worker fails or times out
     */
    @Test
    void fiscalPostingGuardSerializesWithClose() throws Exception {
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        platform.createLegalEntity(admin, "CONCURRENT-POST", "Concurrent posting", "EUR");
        long entity = platform.legalEntities(admin).stream().filter(e -> e.code().equals("CONCURRENT-POST"))
                .findFirst().orElseThrow().id();
        LocalDate date = LocalDate.of(2035, 6, 30);
        platform.createFiscalPeriod(admin, entity, "FY35", LocalDate.of(2035, 1, 1), LocalDate.of(2035, 12, 31));
        long period = platform.fiscalPeriods(admin, entity).getFirst().id();
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch closing = new CountDownLatch(1);
        CountDownLatch closed = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Future<?> posting = executor.submit(() -> {
                new TransactionTemplate(transactions).executeWithoutResult(status -> {
                    platform.requireOpenFiscalPeriodForPosting(admin, entity, date);
                    locked.countDown();
                    try {
                        if (!release.await(10, TimeUnit.SECONDS)) {
                            throw new IllegalStateException("Posting release timed out");
                        }
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException("Posting interrupted", ex);
                    }
                });
                return null;
            });
            try {
                assertTrue(locked.await(10, TimeUnit.SECONDS));
                Future<?> closer = executor.submit(() -> {
                    closing.countDown();
                    platform.closeFiscalPeriod(admin, entity, period);
                    closed.countDown();
                    return null;
                });
                assertTrue(closing.await(10, TimeUnit.SECONDS));
                assertEquals(false, closed.await(200, TimeUnit.MILLISECONDS));
                release.countDown();
                posting.get(15, TimeUnit.SECONDS);
                closer.get(15, TimeUnit.SECONDS);
                assertTrue(platform.fiscalPeriodOn(admin, entity, date).orElseThrow().closed());
            } finally {
                release.countDown();
            }
        }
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
