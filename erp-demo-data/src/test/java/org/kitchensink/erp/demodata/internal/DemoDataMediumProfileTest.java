// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.kitchensink.erp.demodata.api.DemoDataService;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.foundation.api.Actor;
import static org.junit.jupiter.api.Assertions.*;

/** REQ-0002: verifies the Medium size's configured master volume and curated transactions. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:demo-data-medium-test;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=1000",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,classpath:META-INF/kitchensink/crm/db/migration,classpath:META-INF/kitchensink/catalog/db/migration,classpath:META-INF/kitchensink/pricing/db/migration,classpath:META-INF/kitchensink/inventory/db/migration,classpath:META-INF/kitchensink/procurement/db/migration,classpath:META-INF/kitchensink/quotations/db/migration,classpath:META-INF/kitchensink/sales/db/migration,classpath:META-INF/kitchensink/projects/db/migration,classpath:META-INF/kitchensink/workforce/db/migration,classpath:META-INF/kitchensink/demodata/db/migration",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
@org.junit.jupiter.api.Tag("slow")
class DemoDataMediumProfileTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2026, 1, 1);
    @Autowired DemoDataService demo;
    @Autowired JdbcTemplate jdbc;

    /** DEMO-04: creates and counts the default volume in its own disposable database. */
    @Test
    void mediumProfileCreatesDeclaredVolumeAndCuratedTransactions() {
        var run = demo.seed(ADMIN, DemoProfile.MEDIUM, DATE);

        assertEquals("loader-engine-v10", run.version());
        assertEquals(DemoProfile.MEDIUM, run.profile());
        DemoScenarioManifestAssertions.assertManifest(run, 34);
        assertEquals(3, run.entities());
        assertEquals(4_000, run.skus());
        assertEquals(2_500, run.customers());
        assertEquals(200, run.suppliers());
        assertEquals(6, run.warehouses());
        assertEquals(4, run.storeLocations());
        assertEquals(66, run.movements());
        assertEquals(3, run.purchaseOrders());
        assertEquals(26, run.scenarios().size());
        assertEquals(4_000, jdbc.queryForObject("SELECT COUNT(*) FROM catalog_sku", Integer.class));
        assertEquals(669, jdbc.queryForObject("SELECT COUNT(*) FROM catalog_sku s "
                + "JOIN catalog_product p ON p.entity_id = s.entity_id AND p.id = s.product_id "
                + "JOIN catalog_category c ON c.entity_id = p.entity_id AND c.id = p.category_id "
                + "WHERE c.code = 'DEMO-SPARES'", Integer.class));
        assertEquals(169, jdbc.queryForObject("SELECT COUNT(*) FROM catalog_sku s "
                + "JOIN catalog_product p ON p.entity_id = s.entity_id AND p.id = s.product_id "
                + "JOIN catalog_category c ON c.entity_id = p.entity_id AND c.id = p.category_id "
                + "WHERE c.code = 'DEMO-ASSEMBLIES'", Integer.class));
        assertEquals(1_200, jdbc.queryForObject("SELECT COUNT(*) FROM catalog_sku WHERE lifecycle = 'ACTIVE'", Integer.class));
        assertEquals(2_700, jdbc.queryForObject("SELECT COUNT(*) FROM crm_account", Integer.class));
        assertEquals(360, jdbc.queryForObject("SELECT COUNT(*) FROM crm_contact", Integer.class));
        assertEquals(300, jdbc.queryForObject("SELECT COUNT(*) FROM crm_address", Integer.class));
        assertEquals(66, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement", Integer.class));
        assertEquals(6, jdbc.queryForObject("SELECT COUNT(*) FROM quotation_quote", Integer.class));
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order WHERE reference = 'DEMO-SO-001'", Integer.class));
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order WHERE reference = 'DEMO-SO-001' AND status = 'DRAFT'", Integer.class));
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order WHERE reference = 'DEMO-SO-CREDIT-001'", Integer.class));
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order WHERE reference = 'DEMO-SO-CREDIT-001' AND status = 'ON_HOLD'", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM sales_order_reservation", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM sales_invoice_allocation", Integer.class));
        assertEquals(100, jdbc.queryForObject("SELECT COUNT(*) FROM projects_project", Integer.class));
        assertEquals(200, jdbc.queryForObject("SELECT COUNT(*) FROM projects_task", Integer.class));
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM workforce_team", Integer.class));
        assertEquals(100, jdbc.queryForObject("SELECT COUNT(*) FROM workforce_employee", Integer.class));
        assertEquals(100, jdbc.queryForObject("SELECT COUNT(*) FROM workforce_employee WHERE active = TRUE", Integer.class));
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM projects_project WHERE reference = 'DEMO-PROJECT-001'", Integer.class));
        assertEquals(200, jdbc.queryForObject("SELECT COUNT(*) FROM projects_task WHERE reference LIKE 'DEMO-PROJECT-TASK-%'", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM projects_billing_preview", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM projects_cost_snapshot", Integer.class));
        assertEquals(26, jdbc.queryForObject("SELECT COUNT(*) FROM demo_seed_scenario", Integer.class));
        assertEquals(run, demo.seed(ADMIN, DemoProfile.MEDIUM, DATE));
        assertEquals(26, jdbc.queryForObject("SELECT COUNT(*) FROM demo_seed_scenario", Integer.class));
    }
}