// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.FiscalYear;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies the public fiscal-year contract against the migrated Platform service. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=jdbc:h2:mem:fiscal_year_service;DB_CLOSE_DELAY=-1"
})
class FiscalYearServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);

    @Autowired
    PlatformService platform;

    @Autowired
    PlatformTransactionManager transactions;

    @TempDir
    Path temporary;

    /** Explicit ranges have inclusive endpoints, entity scope, gaps and no period or calendar inference. */
    @Test
    void fiscalYearLookupsAreInclusiveOrderedAndEntityScoped() {
        long entity = createEntity("FY-LOOKUP");
        long emptyEntity = createEntity("FY-NO-RANGE");
        LocalDate firstStart = LocalDate.of(2030, 7, 1);
        LocalDate firstEnd = LocalDate.of(2031, 6, 30);
        LocalDate secondStart = firstEnd.plusDays(1);
        LocalDate secondEnd = LocalDate.of(2032, 6, 30);
        LocalDate thirdStart = LocalDate.of(2033, 1, 1);
        LocalDate thirdEnd = LocalDate.of(2033, 12, 31);

        platform.createFiscalPeriod(ADMIN, entity, "Calendar period", LocalDate.of(2030, 1, 1),
                LocalDate.of(2030, 12, 31));
        platform.createFiscalYear(ADMIN, entity, "Cycle after gap", thirdStart, thirdEnd);
        platform.createFiscalYear(ADMIN, entity, "Adjacent cycle", secondStart, secondEnd);
        platform.createFiscalYear(ADMIN, entity, "Autumn ledger", firstStart, firstEnd);

        List<FiscalYear> years = platform.fiscalYears(VIEWER, entity);
        assertEquals(List.of("Autumn ledger", "Adjacent cycle", "Cycle after gap"),
                years.stream().map(FiscalYear::name).toList());
        assertEquals(firstStart, years.getFirst().startsOn());
        assertEquals(firstEnd, years.getFirst().endsOn());
        assertEquals("Autumn ledger", platform.fiscalYearOn(VIEWER, entity, firstStart).orElseThrow().name());
        assertEquals("Autumn ledger", platform.fiscalYearOn(ADMIN, entity, firstEnd).orElseThrow().name());
        assertEquals("Adjacent cycle", platform.fiscalYearOn(ADMIN, entity, secondStart).orElseThrow().name());
        assertEquals("Adjacent cycle", platform.fiscalYearOn(ADMIN, entity, secondEnd).orElseThrow().name());
        assertEquals("Cycle after gap", platform.fiscalYearOn(ADMIN, entity, thirdStart).orElseThrow().name());
        assertEquals("Cycle after gap", platform.fiscalYearOn(ADMIN, entity, thirdEnd).orElseThrow().name());
        assertTrue(platform.fiscalYearOn(ADMIN, entity, firstStart.minusDays(1)).isEmpty());
        assertTrue(platform.fiscalYearOn(ADMIN, entity, secondEnd.plusDays(1)).isEmpty());
        assertTrue(platform.fiscalYearOn(ADMIN, entity, thirdEnd.plusDays(1)).isEmpty());
        assertTrue(platform.fiscalYears(ADMIN, emptyEntity).isEmpty());
        assertTrue(platform.fiscalYearOn(ADMIN, emptyEntity, firstStart).isEmpty());
        assertEquals("Calendar period", platform.fiscalPeriodOn(VIEWER, entity, firstStart).orElseThrow().name());

        platform.setViewerEntityAccess(ADMIN, entity, false);
        assertThrows(SecurityException.class, () -> platform.fiscalYears(VIEWER, entity));
        assertThrows(SecurityException.class, () -> platform.fiscalYearOn(VIEWER, entity, firstStart));
        assertThrows(IllegalArgumentException.class, () -> platform.fiscalYears(ADMIN, -1));
        assertThrows(IllegalArgumentException.class, () -> platform.fiscalYearOn(ADMIN, entity, null));
        assertThrows(SecurityException.class, () -> platform.fiscalYears(null, entity));
    }

    /** Creation validates names and ranges, scopes uniqueness, and commits its audit event atomically. */
    @Test
    void fiscalYearCreationValidatesAndAudits() {
        long entity = createEntity("FY-VALIDATE");
        long otherEntity = createEntity("FY-OTHER");
        int auditBefore = platform.audit(ADMIN).size();
        LocalDate start = LocalDate.of(2037, 1, 1);
        LocalDate end = LocalDate.of(2037, 12, 31);

        platform.createFiscalYear(ADMIN, entity, "  FY Alpha  ", start, end);
        assertEquals("FY Alpha", platform.fiscalYears(ADMIN, entity).getFirst().name());
        assertEquals(auditBefore + 1, platform.audit(ADMIN).size());
        assertEquals(1, platform.searchAudit(ADMIN, "Fiscal year created: FY Alpha for entity " + entity,
                0, 10).entries().size());
        platform.createFiscalYear(ADMIN, otherEntity, "FY Alpha", start, end);
        assertEquals(1, platform.fiscalYears(ADMIN, otherEntity).size());

        int afterValidCreates = platform.audit(ADMIN).size();
        assertThrows(SecurityException.class,
                () -> platform.createFiscalYear(VIEWER, entity, "Viewer", start, end));
        assertThrows(SecurityException.class,
                () -> platform.createFiscalYear(null, entity, "No actor", start, end));
        assertThrows(IllegalArgumentException.class,
                () -> platform.createFiscalYear(ADMIN, entity, "FY Alpha", LocalDate.of(2040, 1, 1),
                        LocalDate.of(2040, 12, 31)));
        assertThrows(IllegalArgumentException.class,
                () -> platform.createFiscalYear(ADMIN, entity, "Overlap", end, end.plusDays(1)));
        assertThrows(IllegalArgumentException.class,
                () -> platform.createFiscalYear(ADMIN, entity, "Reverse", end, start));
        assertThrows(IllegalArgumentException.class,
                () -> platform.createFiscalYear(ADMIN, entity, "Missing start", null, end));
        assertThrows(IllegalArgumentException.class,
                () -> platform.createFiscalYear(ADMIN, entity, "Missing end", start, null));
        assertThrows(IllegalArgumentException.class,
                () -> platform.createFiscalYear(ADMIN, entity, null, start, end));
        assertThrows(IllegalArgumentException.class,
                () -> platform.createFiscalYear(ADMIN, entity, "   ", start, end));
        assertThrows(IllegalArgumentException.class,
                () -> platform.createFiscalYear(ADMIN, entity, "x".repeat(41), start, end));
        assertThrows(IllegalArgumentException.class,
                () -> platform.createFiscalYear(ADMIN, -1, "Missing entity", start, end));
        assertEquals(afterValidCreates, platform.audit(ADMIN).size());
        assertEquals(1, platform.fiscalYears(ADMIN, entity).size());

        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            platform.createFiscalYear(ADMIN, entity, "Rolled back", LocalDate.of(2041, 1, 1),
                    LocalDate.of(2041, 12, 31));
            assertEquals(afterValidCreates + 1, platform.audit(ADMIN).size());
            status.setRollbackOnly();
        });
        assertEquals(afterValidCreates, platform.audit(ADMIN).size());
        assertEquals(1, platform.fiscalYears(ADMIN, entity).size());
    }

    /** A committed fiscal-year definition remains available after the application reopens its file database. */
    @Test
    void fiscalYearPersistsAcrossApplicationRestart() throws Exception {
        Path database = temporary.resolve("fiscal-year-restart/kitchensink");
        Files.createDirectories(database.getParent());
        FiscalYear created;
        try (ConfigurableApplicationContext context = openDatabase(database)) {
            PlatformService service = context.getBean(PlatformService.class);
            service.createFiscalYear(ADMIN, 1, "Restarted ledger", LocalDate.of(2028, 4, 1),
                    LocalDate.of(2029, 3, 31));
            created = service.fiscalYears(ADMIN, 1).getFirst();
        }

        try (ConfigurableApplicationContext context = openDatabase(database)) {
            PlatformService service = context.getBean(PlatformService.class);
            assertEquals(created, service.fiscalYearOn(ADMIN, 1, created.startsOn()).orElseThrow());
        }
    }

    /** Competing inclusive overlaps serialize on the owning entity and only one commits. */
    @Test
    void concurrentOverlappingFiscalYearsCannotBothCommit() throws Exception {
        long entity = createEntity("FY-CONCURRENT");
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Future<Boolean> first = executor.submit(() -> createConcurrentYear(start, entity, "Concurrent A"));
            Future<Boolean> second = executor.submit(() -> createConcurrentYear(start, entity, "Concurrent B"));
            start.countDown();
            assertTrue(first.get(15, TimeUnit.SECONDS) ^ second.get(15, TimeUnit.SECONDS));
        }
        assertEquals(1, platform.fiscalYears(ADMIN, entity).size());
        long createdEvents = platform.searchAudit(ADMIN, "Fiscal year created: Concurrent", 0, 10).entries().stream()
                .filter(entry -> entry.description().endsWith("for entity " + entity)).count();
        assertEquals(1, createdEvents);
    }

    /** Creates a legal entity for an isolated public-service assertion. */
    private long createEntity(String code) {
        platform.createLegalEntity(ADMIN, code, code, "EUR");
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow().id();
    }

    /** Attempts one side of the concurrent overlap and reports only the expected business rejection. */
    private boolean createConcurrentYear(CountDownLatch start, long entityId, String name) throws Exception {
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Start timed out");
        }
        try {
            platform.createFiscalYear(ADMIN, entityId, name, LocalDate.of(2050, 1, 1), LocalDate.of(2050, 12, 31));
            return true;
        } catch (IllegalArgumentException ex) {
            assertEquals("Fiscal year overlaps an existing fiscal year.", ex.getMessage());
            return false;
        }
    }

    /** Opens the composed application against one disposable file database. */
    private static ConfigurableApplicationContext openDatabase(Path database) {
        return new SpringApplicationBuilder(KitchenSinkApplication.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=" + databaseUrl(database), "--spring.datasource.username=sa",
                        "--spring.datasource.password=", "--logging.level.root=WARN");
    }

    /** Builds a file-based H2 URL for this test's disposable application contexts. */
    private static String databaseUrl(Path database) {
        return "jdbc:h2:file:" + database.toAbsolutePath().normalize();
    }
}