// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.demodata.api.DemoDataService;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.demodata.api.DemoProgress;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import static org.junit.jupiter.api.Assertions.*;

/** REQ-0002-R1 to R4: sizes, end date, determinism, part status, progress, resume and repeat, with test parts. */
@SpringBootTest(classes = DemoDataTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:demo-engine-test;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=1000",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/assets/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,classpath:META-INF/kitchensink/storefront/db/migration,"
                + "classpath:META-INF/kitchensink/fulfillment/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,classpath:META-INF/kitchensink/payables/db/migration,"
                + "classpath:META-INF/kitchensink/treasury/db/migration,"
                + "classpath:META-INF/kitchensink/quotations/db/migration,classpath:META-INF/kitchensink/sales/db/migration,"
                + "classpath:META-INF/kitchensink/receivables/db/migration,"
                + "classpath:META-INF/kitchensink/projects/db/migration,classpath:META-INF/kitchensink/workforce/db/migration,"
                + "classpath:META-INF/kitchensink/risk/db/migration,classpath:META-INF/kitchensink/subscriptions/db/migration,"
                + "classpath:META-INF/kitchensink/workflow/db/migration,"
                + "classpath:META-INF/kitchensink/quality/db/migration,"
                + "classpath:META-INF/kitchensink/demodata/db/migration",
        "spring.aop.proxy-target-class=false"})
class DemoLoadEngineTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-06-15T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate TODAY = LocalDate.of(2026, 6, 15);

    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;
    @Autowired PlatformService platform;

    /** A part that records its runs and can be told to fail once, after writing a row of its own. */
    private final class TestPart implements DemoPart {
        private final String key;
        private final AtomicInteger runs = new AtomicInteger();
        private final List<Long> randoms = new ArrayList<>();
        private boolean failNext;

        TestPart(String key) { this.key = key; }

        @Override public String key() { return key; }
        @Override public String title() { return "Part " + key; }

        @Override
        public DemoCounts load(DemoLoadContext context) {
            runs.incrementAndGet();
            jdbc.update("INSERT INTO demo_seed_scenario(scenario_number, entity_id, title, expected_state, path) "
                    + "VALUES((SELECT COALESCE(MAX(scenario_number), 0) + 1 FROM demo_seed_scenario), 1, ?, 'x', '/x')",
                    key);
            randoms.add(context.random(key).nextLong());
            if (failNext) {
                failNext = false;
                throw new IllegalStateException("Injected failure in " + key);
            }
            return new DemoCounts(0, 0, 0, 0, 0, 0, 0, 0, 5);
        }
    }

    private DemoDataService engine(DemoPart... parts) {
        return engine(false, false, parts);
    }

    private DemoDataService engine(boolean allowTestOnlySizes, boolean allowManualLargeProfileRun,
                                   DemoPart... parts) {
        jdbc.update("DELETE FROM demo_seed_scenario");
        jdbc.update("DELETE FROM demo_seed_run");
        jdbc.update("DELETE FROM demo_load_part");
        jdbc.update("DELETE FROM demo_load");
        return new JdbcDemoDataService(jdbc, transactions, platform, List.of(parts), CLOCK, allowTestOnlySizes,
                allowManualLargeProfileRun);
    }

    /** Small is the default, Big and Huge are configured, and the old Standard and Large are gone. */
    @Test
    void sizesAreConfiguredWithRequirementTargets() {
        assertEquals(List.of("TINY", "SMALL", "MEDIUM", "BIG", "HUGE"),
                java.util.Arrays.stream(DemoProfile.values()).map(Enum::name).toList());
        assertEquals(1_200, DemoProfile.SMALL.targets().products());
        assertEquals(60_000, DemoProfile.HUGE.targets().products());
        assertEquals(1_500, DemoProfile.HUGE.targets().employees());
        assertEquals(1_200, java.util.stream.IntStream.range(0, 3)
                .map(i -> org.kitchensink.erp.demodata.api.DemoTargets.share(1_200, i)).sum());
        assertEquals(3, java.util.stream.IntStream.range(0, 3)
                .map(i -> org.kitchensink.erp.demodata.api.DemoTargets.share(1_001, i)).max().getAsInt() - 331);
        assertTrue(DemoProfile.TINY.testOnly() && !DemoProfile.SMALL.testOnly());
        assertThrows(IllegalArgumentException.class, () -> engine(new TestPart("A")).seed(ADMIN, DemoProfile.TINY, TODAY));
        assertTrue(DemoProfile.SMALL.available() && DemoProfile.MEDIUM.available());
        assertEquals(List.of(DemoProfile.SMALL, DemoProfile.MEDIUM), DemoProfile.operatorOptions(false));
        assertEquals(List.of(DemoProfile.SMALL, DemoProfile.MEDIUM, DemoProfile.BIG, DemoProfile.HUGE),
                DemoProfile.operatorOptions(true));
        assertFalse(DemoProfile.operatorOptions(true).contains(DemoProfile.TINY));
        for (DemoProfile profile : List.of(DemoProfile.BIG, DemoProfile.HUGE)) {
            assertFalse(profile.available());
            assertFalse(profile.availableForManualRun(false));
            assertTrue(profile.availableForManualRun(true));
            TestPart neverRun = new TestPart("UNAVAILABLE-" + profile.name());
            assertThrows(IllegalArgumentException.class,
                    () -> engine(true, false, neverRun).seed(ADMIN, profile, TODAY));
            assertEquals(0, neverRun.runs.get(), profile.name() + " must not invoke a content part");
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM demo_load", Integer.class),
                    profile.name() + " must not start a dataset load");
        }
    }

    /** A synthetic manifest row exercises Big/Huge reads without creating a demo load or invoking any part. */
    @Test
    void largeProfileManifestShapeCanBeReadWithoutSeeding() {
        DemoDataService demo = engine();
        for (DemoProfile profile : List.of(DemoProfile.BIG, DemoProfile.HUGE)) {
            jdbc.update("DELETE FROM demo_seed_scenario");
            jdbc.update("DELETE FROM demo_seed_run");
            String fingerprint = "a".repeat(64);
            insertLargeProfileManifest(profile, fingerprint);
            for (int scenario = 1; scenario <= 40; scenario++) {
                jdbc.update("INSERT INTO demo_seed_scenario(scenario_number, entity_id, title, expected_state, path) "
                                + "VALUES(?, 1, ?, 'READY', '/demo')",
                        scenario, "Scenario " + scenario);
            }

            DemoRun run = demo.current(ADMIN).orElseThrow();
            assertEquals(JdbcDemoDataService.VERSION, run.version());
            assertEquals(profile, run.profile());
            assertEquals(fingerprint, run.fingerprint());
            assertEquals(TODAY, run.endDate());
            assertEquals(3, run.entities());
            assertEquals(profile.targets().products() + 3, run.skus());
            assertEquals(profile.targets().customers(), run.customers());
            assertEquals(profile.targets().suppliers(), run.suppliers());
            assertEquals(6, run.warehouses());
            assertEquals(4, run.storeLocations());
            assertEquals(profile.targets().purchaseOrders(), run.purchaseOrders());
            assertEquals(profile.targets().salesOrders(), run.salesOrders());
            assertEquals(profile.targets().serviceTickets(), run.serviceTickets());
            assertEquals(profile.targets().productionOrders(), run.productionOrders());
            assertEquals(40, run.scenarios().size());
        }
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM demo_load", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM catalog_sku", Integer.class));
    }

    private void insertLargeProfileManifest(DemoProfile profile, String fingerprint) {
        var targets = profile.targets();
        Object[] values = {JdbcDemoDataService.VERSION, profile.name(), TODAY, fingerprint, 3,
                targets.products() + 3, targets.customers(), targets.suppliers(), 6, 4, 0,
                targets.purchaseOrders(), targets.salesOrders(), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                0, 0, targets.serviceTickets(), targets.productionOrders()};
        String columns = "seed_version, profile, reference_date, fingerprint, entities, skus, customers, suppliers, "
                + "warehouses, stores, movements, purchase_orders, sales_orders, receivable_invoices, "
                + "receivable_payments, payable_invoices, payable_payments, subscriptions, subscription_invoices, "
                + "subscription_payments, fixed_assets, sales_returns, fulfillment_returns, "
                + "customer_return_dispositions, receivable_credits, receivable_refunds, service_tickets, "
                + "production_orders";
        String placeholders = String.join(", ", java.util.Collections.nCopies(values.length, "?"));
        jdbc.update("INSERT INTO demo_seed_run(id, " + columns + ") VALUES (1, " + placeholders + ")", values);
    }

    /** The end date defaults to the clock's day, may be any past day, and never the future. */
    @Test
    void endDateDefaultsToTodayAndRejectsTheFuture() {
        DemoDataService demo = engine(new TestPart("A"));
        assertEquals(TODAY, demo.defaultEndDate());
        assertThrows(IllegalArgumentException.class, () -> demo.seed(ADMIN, DemoProfile.SMALL, TODAY.plusDays(1)));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM demo_load", Integer.class));
        DemoRun run = demo.seed(ADMIN, DemoProfile.SMALL, TODAY);
        assertEquals(TODAY, run.endDate());
        assertEquals(LocalDate.of(2024, 6, 16), run.historyStartsOn());
        assertEquals(LocalDate.of(2024, 2, 29), engine(new TestPart("A")).seed(ADMIN, DemoProfile.SMALL,
                LocalDate.of(2026, 2, 28)).historyStartsOn());
    }

    /** Parts commit one by one, progress is persisted and the manifest appears only after the last part. */
    @Test
    void progressTracksNamedPartsAndManifestComesLast() {
        TestPart first = new TestPart("A");
        TestPart second = new TestPart("B");
        DemoDataService demo = engine(first, second);
        assertEquals(new DemoProgress("NOT_STARTED", "", 0, 0, 0, 0.0, ""), demo.progress(ADMIN));
        second.failNext = true;
        assertThrows(IllegalStateException.class, () -> demo.seed(ADMIN, DemoProfile.SMALL, TODAY));
        DemoProgress failed = demo.progress(ADMIN);
        assertEquals("FAILED", failed.state());
        assertEquals("Part B", failed.currentPart());
        assertEquals(1, failed.partsCompleted());
        assertEquals(2, failed.partCount());
        assertEquals(0.5, failed.fraction(), 0.0001);
        assertEquals(5, failed.itemsLoaded());
        assertTrue(failed.failure().contains("Injected failure in B"));
        assertTrue(demo.current(ADMIN).isEmpty());
        assertEquals("COMPLETE", jdbc.queryForObject("SELECT status FROM demo_load_part WHERE part_key = 'A'", String.class));
        assertEquals("FAILED", jdbc.queryForObject("SELECT status FROM demo_load_part WHERE part_key = 'B'", String.class));
    }

    /** An interrupted load resumes without repeating a committed part or keeping the failed part's rows. */
    @Test
    void interruptedLoadResumesWithoutDuplicates() {
        TestPart first = new TestPart("A");
        TestPart second = new TestPart("B");
        DemoDataService demo = engine(first, second);
        second.failNext = true;
        assertThrows(IllegalStateException.class, () -> demo.seed(ADMIN, DemoProfile.SMALL, TODAY));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM demo_seed_scenario", Integer.class));

        assertThrows(IllegalArgumentException.class, () -> demo.seed(ADMIN, DemoProfile.MEDIUM, TODAY));
        assertThrows(IllegalArgumentException.class, () -> demo.seed(ADMIN, DemoProfile.SMALL, TODAY.minusDays(1)));

        DemoRun run = demo.seed(ADMIN, DemoProfile.SMALL, TODAY);
        assertEquals(1, first.runs.get());
        assertEquals(2, second.runs.get());
        assertEquals(List.of("A", "B"), jdbc.queryForList("SELECT title FROM demo_seed_scenario ORDER BY scenario_number", String.class));
        assertEquals(List.of(1, 2), run.scenarios().stream().map(s -> s.number()).toList());
        assertEquals(new DemoProgress("COMPLETE", "", 2, 2, 10, 1.0, ""), demo.progress(ADMIN));
        assertEquals(second.randoms.get(0), second.randoms.get(1), "a resumed part draws the same random values");
    }

    /** Repeating a completed load changes nothing and runs no part. */
    @Test
    void repeatingACompletedLoadIsANoOp() {
        TestPart only = new TestPart("A");
        DemoDataService demo = engine(only);
        DemoRun run = demo.seed(ADMIN, DemoProfile.SMALL, TODAY);
        int audit = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);
        assertEquals(run, demo.seed(ADMIN, DemoProfile.SMALL, TODAY));
        assertEquals(1, only.runs.get());
        assertEquals(audit, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM demo_seed_scenario", Integer.class));
        assertThrows(IllegalArgumentException.class, () -> demo.seed(ADMIN, DemoProfile.MEDIUM, TODAY));
        assertThrows(IllegalArgumentException.class, () -> demo.seed(ADMIN, DemoProfile.SMALL, TODAY.minusDays(1)));
    }

    /** The random source depends only on version, size, end date and part, never on the clock. */
    @Test
    void randomnessIsDeterministic() {
        DemoLoadContext a = new DemoLoadContext(ADMIN, DemoProfile.SMALL, TODAY, CLOCK, "v", s -> { });
        DemoLoadContext sameInputsLaterClock = new DemoLoadContext(ADMIN, DemoProfile.SMALL, TODAY,
                Clock.fixed(Instant.parse("2030-01-01T00:00:00Z"), ZoneOffset.UTC), "v", s -> { });
        assertEquals(a.random("P").nextLong(), sameInputsLaterClock.random("P").nextLong());
        assertNotEquals(a.random("P").nextLong(), a.random("Q").nextLong());
        assertNotEquals(a.random("P").nextLong(), new DemoLoadContext(ADMIN, DemoProfile.MEDIUM, TODAY, CLOCK, "v",
                s -> { }).random("P").nextLong());
        assertNotEquals(a.random("P").nextLong(), new DemoLoadContext(ADMIN, DemoProfile.SMALL, TODAY.minusDays(1),
                CLOCK, "v", s -> { }).random("P").nextLong());
    }
}
