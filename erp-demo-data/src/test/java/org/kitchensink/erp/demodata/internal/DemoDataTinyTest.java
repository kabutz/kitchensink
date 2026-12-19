// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.demodata.api.DemoDataService;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.foundation.api.Actor;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.*;

/** REQ-0002 normal build: the test-only TINY size checks determinism, the end-date boundary, the guided scenarios and the
 * rule that a packaged application cannot load it. */
class DemoDataTinyTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate END = LocalDate.of(2025, 11, 30);
    private static final String LOCATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/crm/db/migration,classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/pricing/db/migration,classpath:META-INF/kitchensink/inventory/db/migration,"
            + "classpath:META-INF/kitchensink/procurement/db/migration,"
            + "classpath:META-INF/kitchensink/quotations/db/migration,classpath:META-INF/kitchensink/sales/db/migration,"
            + "classpath:META-INF/kitchensink/projects/db/migration,classpath:META-INF/kitchensink/workforce/db/migration,"
            + "classpath:META-INF/kitchensink/demodata/db/migration";
    private static final List<String> TABLES = List.of("catalog_sku", "crm_account", "crm_contact", "crm_address",
            "inventory_movement", "quotation_quote", "sales_order", "projects_project", "projects_task",
            "workforce_employee", "demo_seed_scenario", "demo_load_part");

    private record Snapshot(DemoRun run, Map<String, Integer> counts, LocalDate lastMovement, String partStatuses) {}

    private static Snapshot load(String name) {
        try (var context = new SpringApplicationBuilder(DemoDataTestApplication.class).web(WebApplicationType.NONE)
                .properties("spring.datasource.url=jdbc:h2:mem:" + name + ";DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=1000",
                        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
                        "spring.flyway.locations=" + LOCATIONS, "spring.aop.proxy-target-class=false", "kitchensink.demo.allow-tiny=true").run()) {
            DemoRun run = context.getBean(DemoDataService.class).seed(ADMIN, DemoProfile.TINY, END);
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            Map<String, Integer> counts = new java.util.TreeMap<>();
            for (String table : TABLES) {
                counts.put(table, jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class));
            }
            LocalDate last = jdbc.queryForObject("SELECT MAX(movement_date) FROM inventory_movement", LocalDate.class);
            String statuses = String.join(",", jdbc.queryForList(
                    "SELECT part_key || ':' || status FROM demo_load_part ORDER BY ordinal", String.class));
            return new Snapshot(run, counts, last, statuses);
        }
    }

    /** Same version, size and end date on two fresh databases give the same counts, manifest and parts. */
    @Test
    void sameInputsGiveTheSameContentAndNothingIsDatedAfterTheEndDate() {
        Snapshot first = load("tiny-determinism-a");
        Snapshot second = load("tiny-determinism-b");
        assertEquals(first.run(), second.run());
        assertEquals(first.counts(), second.counts());
        assertEquals(first.partStatuses(), second.partStatuses());
        assertEquals(66, first.counts().get("catalog_sku"));
        assertEquals(26, first.run().scenarios().size());
        DemoScenarioManifestAssertions.assertManifest(first.run(), 2);
        assertEquals(36, first.counts().get("crm_account"));
        assertEquals(END, first.run().endDate());
        assertFalse(first.lastMovement().isAfter(END), "no movement after the end date: " + first.lastMovement());
        assertFalse(second.lastMovement().isAfter(END));
        assertEquals("MASTER-DEMO-MFG:COMPLETE,MASTER-DEMO-WHOLESALE:COMPLETE,MASTER-DEMO-RETAIL:COMPLETE",
                first.partStatuses());
    }

    /** Without the test property the size is rejected, as in a packaged application, and nothing is created. */
    @Test
    void tinyIsRejectedUnlessTestsAllowIt() {
        try (var context = new SpringApplicationBuilder(DemoDataTestApplication.class).web(WebApplicationType.NONE)
                .properties("spring.datasource.url=jdbc:h2:mem:tiny-rejected;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=1000",
                        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
                        "spring.flyway.locations=" + LOCATIONS, "spring.aop.proxy-target-class=false").run()) {
            DemoDataService demo = context.getBean(DemoDataService.class);
            assertThrows(IllegalArgumentException.class, () -> demo.seed(ADMIN, DemoProfile.TINY, END));
            assertTrue(demo.current(ADMIN).isEmpty());
            assertEquals(0, context.getBean(JdbcTemplate.class).queryForObject("SELECT COUNT(*) FROM demo_load", Integer.class));
        }
    }
}
