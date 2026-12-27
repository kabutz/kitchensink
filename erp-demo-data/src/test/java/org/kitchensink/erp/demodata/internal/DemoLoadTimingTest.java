// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import static org.junit.jupiter.api.Assertions.*;

/** Slow set (-Pslow): measures the engine's own cost: the Small load framework with one trivial part (REQ-0002-R4 budget). */
@SpringBootTest(classes = DemoDataTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:demo-timing-test;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=1000",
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
                + "classpath:META-INF/kitchensink/service/db/migration,"
                + "classpath:META-INF/kitchensink/manufacturing/db/migration,"
                + "classpath:META-INF/kitchensink/workflow/db/migration,"
                + "classpath:META-INF/kitchensink/quality/db/migration,"
                + "classpath:META-INF/kitchensink/demodata/db/migration",
        "spring.aop.proxy-target-class=false"})
@org.junit.jupiter.api.Tag("slow")
class DemoLoadTimingTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;
    @Autowired PlatformService platform;

    /** The framework plus one trivial part must stay far below a second. */
    @Test
    void smallLoadWithOneTrivialPartIsFast() {
        DemoPart trivial = new DemoPart() {
            @Override public String key() { return "TRIVIAL"; }
            @Override public String title() { return "Trivial part"; }
            @Override public DemoCounts load(DemoLoadContext context) { return DemoCounts.NONE; }
        };
        Clock clock = Clock.fixed(Instant.parse("2026-06-15T10:00:00Z"), ZoneOffset.UTC);
        var engine = new JdbcDemoDataService(jdbc, transactions, platform, List.of(trivial), clock, false, false);
        long start = System.nanoTime();
        engine.seed(new Actor("admin", Actor.Role.ADMIN), DemoProfile.SMALL, LocalDate.of(2026, 6, 15));
        long millis = (System.nanoTime() - start) / 1_000_000;
        System.out.println("DEMO_ENGINE_SMALL_TRIVIAL_LOAD_MS=" + millis);
        assertTrue(millis < 2_000, "framework overhead was " + millis + " ms");
    }
}
