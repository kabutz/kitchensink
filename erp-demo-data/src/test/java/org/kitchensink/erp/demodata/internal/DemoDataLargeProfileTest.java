// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.kitchensink.erp.demodata.api.DemoDataService;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.foundation.api.Actor;
import static org.junit.jupiter.api.Assertions.*;

/** DEMO-04: verifies the opt-in large profile scales Standard master records fivefold. */
class DemoDataLargeProfileTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2026, 1, 1);
    private static final Path DATABASE_FILE = Path.of("target", "demo-data-large-" + UUID.randomUUID()).toAbsolutePath();
    private static final String DATABASE_URL = "jdbc:h2:file:" + DATABASE_FILE + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=1000";
    private static final String FLYWAY_LOCATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/crm/db/migration,classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/pricing/db/migration,classpath:META-INF/kitchensink/inventory/db/migration,"
            + "classpath:META-INF/kitchensink/procurement/db/migration,"
            + "classpath:META-INF/kitchensink/quotations/db/migration,classpath:META-INF/kitchensink/sales/db/migration,"
            + "classpath:META-INF/kitchensink/projects/db/migration,classpath:META-INF/kitchensink/workforce/db/migration,"
            + "classpath:META-INF/kitchensink/demodata/db/migration";

    private static SpringApplicationBuilder application() {
        return new SpringApplicationBuilder(DemoDataTestApplication.class).web(WebApplicationType.NONE)
                .properties("spring.datasource.url=" + DATABASE_URL,
                        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
                        "spring.flyway.locations=" + FLYWAY_LOCATIONS,
                        "spring.aop.proxy-target-class=false");
    }

    /** Verifies Large profile volume, repeat safety, and persistence across application restart. */
    @Test
    void largeProfileIsOptInAndCreatesFiveTimesStandardMasterRecords() throws Exception {
        DemoProfile large = DemoProfile.LARGE;
        try {
            DemoRun run;
            try (var initial = application().run()) {
                DemoDataService demo = initial.getBean(DemoDataService.class);
                JdbcTemplate jdbc = initial.getBean(JdbcTemplate.class);
                run = demo.seed(ADMIN, large, DATE);

                assertEquals("master-and-scenarios-v9", run.version());
                assertEquals(large, run.profile());
                assertEquals(3, run.entities());
                assertEquals(60_000, run.skus());
                DemoScenarioManifestAssertions.assertManifest(run, 500);
                assertEquals(40_000, run.customers());
                assertEquals(3_000, run.suppliers());
                assertEquals(6, run.warehouses());
                assertEquals(4, run.storeLocations());
                assertEquals(66, run.movements());
                assertEquals(3, run.purchaseOrders());
                assertEquals(26, run.scenarios().size());
                assertEquals(60_000, jdbc.queryForObject("SELECT COUNT(*) FROM catalog_sku", Integer.class));
                assertEquals(3, jdbc.queryForObject("SELECT COUNT(DISTINCT entity_id) FROM catalog_sku", Integer.class));
                assertEquals(java.util.List.of(20_000, 20_000, 20_000),
                        jdbc.queryForList("SELECT COUNT(*) FROM catalog_sku GROUP BY entity_id", Integer.class));
                assertEquals(10_050, jdbc.queryForObject("SELECT COUNT(*) FROM catalog_sku s "
                        + "JOIN catalog_product p ON p.entity_id = s.entity_id AND p.id = s.product_id "
                        + "JOIN catalog_category c ON c.entity_id = p.entity_id AND c.id = p.category_id "
                        + "WHERE c.code = 'DEMO-SPARES'", Integer.class));
                assertEquals(43_000, jdbc.queryForObject("SELECT COUNT(*) FROM crm_account", Integer.class));
                assertEquals(1_500, jdbc.queryForObject("SELECT COUNT(*) FROM workforce_employee", Integer.class));
                assertEquals(1_500, jdbc.queryForObject("SELECT COUNT(*) FROM projects_project", Integer.class));
                assertEquals(3_000, jdbc.queryForObject("SELECT COUNT(*) FROM projects_task", Integer.class));
                assertEquals(1_206, jdbc.queryForObject(
                        "SELECT COUNT(*) FROM catalog_sku WHERE lifecycle = 'ACTIVE'", Integer.class));

                assertEquals(run, demo.current(ADMIN).orElseThrow());
                assertEquals(run, demo.seed(ADMIN, large, DATE));
                assertEquals(60_000, jdbc.queryForObject("SELECT COUNT(*) FROM catalog_sku", Integer.class));
                assertEquals(26, jdbc.queryForObject("SELECT COUNT(*) FROM demo_seed_scenario", Integer.class));
                assertThrows(IllegalArgumentException.class, () -> demo.seed(ADMIN, DemoProfile.STANDARD, DATE));
            }
            try (var restarted = application().run()) {
                assertEquals(run, restarted.getBean(DemoDataService.class).current(ADMIN).orElseThrow());
                assertEquals(60_000, restarted.getBean(JdbcTemplate.class)
                        .queryForObject("SELECT COUNT(*) FROM catalog_sku", Integer.class));
            }
        } finally {
            Files.deleteIfExists(Path.of(DATABASE_FILE + ".mv.db"));
            Files.deleteIfExists(Path.of(DATABASE_FILE + ".trace.db"));
        }
    }
}