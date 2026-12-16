// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.kitchensink.erp.demodata.api.DemoDataService;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;

import static org.junit.jupiter.api.Assertions.*;

/** File-H2 replay, rollback, profile/date conflict, concurrency, and restart regressions. */
class DemoDataSeedSafetyTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2026, 1, 1);
    private static final String FLYWAY_LOCATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/crm/db/migration,classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/pricing/db/migration,classpath:META-INF/kitchensink/inventory/db/migration,"
            + "classpath:META-INF/kitchensink/procurement/db/migration,"
            + "classpath:META-INF/kitchensink/quotations/db/migration,classpath:META-INF/kitchensink/sales/db/migration,"
            + "classpath:META-INF/kitchensink/projects/db/migration,classpath:META-INF/kitchensink/workforce/db/migration,"
            + "classpath:META-INF/kitchensink/demodata/db/migration";

    @TempDir
    Path temporary;

    /** A failure in the final audit insert rolls back every seed write and permits an exact retry. */
    @Test
    void failedCompletionAuditRollsBackStandardSeedAndAllowsRetry() throws Exception {
        Path database = database("audit-failure");
        try (var context = application(database).run()) {
            DemoDataService demo = context.getBean(DemoDataService.class);
            PlatformService platform = context.getBean(PlatformService.class);
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            int entityCount = platform.legalEntities(ADMIN).size();
            int auditCount = count(jdbc, "organization_audit");
            jdbc.execute("ALTER TABLE organization_audit ADD CONSTRAINT ck_test_seed_audit_failure "
                    + "CHECK (description NOT LIKE 'Completed fictional demo seed%')");

            assertThrows(DataIntegrityViolationException.class,
                    () -> demo.seed(ADMIN, DemoProfile.STANDARD, DATE));

            assertTrue(demo.current(ADMIN).isEmpty());
            assertEquals(entityCount, platform.legalEntities(ADMIN).size());
            assertEquals(auditCount, count(jdbc, "organization_audit"));
            assertNoSeedData(jdbc);

            jdbc.execute("ALTER TABLE organization_audit DROP CONSTRAINT ck_test_seed_audit_failure");
            DemoRun run = demo.seed(ADMIN, DemoProfile.STANDARD, DATE);
            assertEquals(DemoProfile.STANDARD, run.profile());
            assertEquals(12_000, run.skus());
            assertEquals(26, run.scenarios().size());
            assertEquals(entityCount + 3, platform.legalEntities(ADMIN).size());
            assertEquals(12_000, count(jdbc, "catalog_sku"));
            assertEquals(26, count(jdbc, "demo_seed_scenario"));
        }
    }

    /** Exact Standard replay survives conflicts, application-context shutdown, and restart. */
    @Test
    void standardSeedReplayRejectsChangedProfileAndDateAcrossRestart() throws Exception {
        Path database = database("standard-restart");
        DemoRun run;
        try (var initial = application(database).run()) {
            DemoDataService demo = initial.getBean(DemoDataService.class);
            JdbcTemplate jdbc = initial.getBean(JdbcTemplate.class);
            run = demo.seed(ADMIN, DemoProfile.STANDARD, DATE);
            assertEquals(run, demo.seed(ADMIN, DemoProfile.STANDARD, DATE));
            assertEquals(12_000, count(jdbc, "catalog_sku"));
            assertEquals(26, count(jdbc, "demo_seed_scenario"));

            assertThrows(IllegalArgumentException.class, () -> demo.seed(ADMIN, DemoProfile.LARGE, DATE));
            assertThrows(IllegalArgumentException.class,
                    () -> demo.seed(ADMIN, DemoProfile.STANDARD, DATE.plusDays(1)));
            assertEquals(run, demo.current(ADMIN).orElseThrow());
            assertEquals(12_000, count(jdbc, "catalog_sku"));
            assertEquals(26, count(jdbc, "demo_seed_scenario"));
        }

        try (var restarted = application(database).run()) {
            DemoDataService demo = restarted.getBean(DemoDataService.class);
            JdbcTemplate jdbc = restarted.getBean(JdbcTemplate.class);
            assertEquals(run, demo.current(ADMIN).orElseThrow());
            assertEquals(run, demo.seed(ADMIN, DemoProfile.STANDARD, DATE));
            assertEquals(12_000, count(jdbc, "catalog_sku"));
            assertEquals(26, count(jdbc, "demo_seed_scenario"));
        }
    }

    /** Two simultaneous Standard requests against one file database return one manifest and one recipe. */
    @Test
    void concurrentStandardSeedRequestsReturnSameFileDatabaseManifest() throws Exception {
        Path database = database("standard-concurrent");
        try (var context = application(database).run()) {
            DemoDataService demo = context.getBean(DemoDataService.class);
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            PlatformService platform = context.getBean(PlatformService.class);
            int entityCount = platform.legalEntities(ADMIN).size();
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            Callable<DemoRun> seed = () -> {
                ready.countDown();
                assertTrue(start.await(10, TimeUnit.SECONDS));
                return demo.seed(ADMIN, DemoProfile.STANDARD, DATE);
            };
            try (var pool = Executors.newFixedThreadPool(2)) {
                var first = pool.submit(seed);
                var second = pool.submit(seed);
                assertTrue(ready.await(10, TimeUnit.SECONDS));
                start.countDown();
                DemoRun run = first.get(300, TimeUnit.SECONDS);
                assertEquals(run, second.get(300, TimeUnit.SECONDS));
                assertEquals(DemoProfile.STANDARD, run.profile());
                assertEquals(entityCount + 3, platform.legalEntities(ADMIN).size());
                assertEquals(12_000, count(jdbc, "catalog_sku"));
                assertEquals(8_600, count(jdbc, "crm_account"));
                assertEquals(66, count(jdbc, "inventory_movement"));
                assertEquals(6, count(jdbc, "quotation_quote"));
                assertEquals(6, count(jdbc, "sales_order"));
                assertEquals(26, count(jdbc, "demo_seed_scenario"));
                assertEquals(1, count(jdbc, "demo_seed_run"));
            }
        }
    }

    private Path database(String name) throws Exception {
        Path file = temporary.resolve(name).resolve("kitchensink");
        Files.createDirectories(file.getParent());
        return file;
    }

    private static SpringApplicationBuilder application(Path database) {
        String url = "jdbc:h2:file:" + database.toAbsolutePath().normalize()
                + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=1000";
        return new SpringApplicationBuilder(DemoDataTestApplication.class).web(WebApplicationType.NONE)
                .properties("spring.datasource.url=" + url,
                        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
                        "spring.flyway.locations=" + FLYWAY_LOCATIONS,
                        "spring.aop.proxy-target-class=false");
    }

    private static void assertNoSeedData(JdbcTemplate jdbc) {
        assertEquals(0, count(jdbc, "demo_seed_run"));
        assertEquals(0, count(jdbc, "demo_seed_scenario"));
        assertEquals(0, count(jdbc, "catalog_sku"));
        assertEquals(0, count(jdbc, "crm_account"));
        assertEquals(0, count(jdbc, "inventory_movement"));
        assertEquals(0, count(jdbc, "quotation_quote"));
        assertEquals(0, count(jdbc, "sales_order"));
        assertEquals(0, count(jdbc, "projects_project"));
        assertEquals(0, count(jdbc, "workforce_employee"));
    }

    private static int count(JdbcTemplate jdbc, String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }
}