// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.demodata.api.DemoDataService;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;

/** Proves production postings roll back with their DemoPart and retry without duplicate records. */
class ManufacturingProductionHistoryRollbackTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate END = LocalDate.of(2025, 11, 30);

    static final class ProbeState {
        private final AtomicInteger checkpointRuns = new AtomicInteger();
        private volatile int movementsBeforeProduction;
        private volatile int auditRowsBeforeProduction;
    }

    @Test
    void productionPartFailureRollsBackAndRetryCreatesOneDeterministicHistory() {
        try (var context = new SpringApplicationBuilder(DemoDataTestApplication.class,
                ProductionFailureConfiguration.class).web(WebApplicationType.NONE)
                .properties("spring.datasource.url=jdbc:h2:mem:production-history-retry;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=1000",
                        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
                        "spring.flyway.locations=" + DemoDataTinyTest.LOCATIONS,
                        "spring.aop.proxy-target-class=false", "kitchensink.demo.allow-tiny=true").run()) {
            DemoDataService demo = context.getBean(DemoDataService.class);
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            ProbeState probe = context.getBean(ProbeState.class);
            PlatformService platform = context.getBean(PlatformService.class);
            jdbc.execute("ALTER TABLE workflow_output_report_link ADD CONSTRAINT ck_test_mfg_output_failure "
                    + "CHECK (request_key NOT LIKE 'MFG4B-OUT-T-%')");

            assertThrows(RuntimeException.class, () -> demo.seed(ADMIN, DemoProfile.TINY, END));

            long entityId = platform.legalEntities(ADMIN).stream()
                    .filter(entity -> entity.code().equals("DEMO-MFG")).findFirst().orElseThrow().id();
            assertEquals(1, probe.checkpointRuns.get());
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_work_order", Integer.class));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_production_run", Integer.class));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_operation_confirmation",
                    Integer.class));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_output_report", Integer.class));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM workflow_output_report_link", Integer.class));
            assertEquals(probe.movementsBeforeProduction,
                    jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement", Integer.class));
            assertEquals(probe.auditRowsBeforeProduction,
                    jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class));
            assertEquals("FAILED", jdbc.queryForObject("SELECT status FROM demo_load_part WHERE part_key = ?",
                    String.class, ManufacturingProductionHistoryPart.PART_KEY));

            jdbc.execute("ALTER TABLE workflow_output_report_link DROP CONSTRAINT ck_test_mfg_output_failure");
            var run = demo.seed(ADMIN, DemoProfile.TINY, END);

            assertEquals(3, run.productionOrders());
            assertEquals(1, probe.checkpointRuns.get(), "completed pre-production parts are skipped on retry");
            assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_work_order", Integer.class));
            assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_production_run", Integer.class));
            assertEquals(6, jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_operation_confirmation",
                    Integer.class));
            assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_output_report", Integer.class));
            assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM workflow_output_report_link", Integer.class));
            assertEquals("COMPLETE", jdbc.queryForObject("SELECT status FROM demo_load_part WHERE part_key = ?",
                    String.class, ManufacturingProductionHistoryPart.PART_KEY));
            ManufacturingProductionHistoryAssertions.assertHistory(ADMIN, run, platform,
                    context.getBean(WorkOrderService.class), context.getBean(WorkOrderProductionService.class),
                    context.getBean(InventoryService.class), context.getBean(AccountingService.class),
                    context.getBean(Clock.class));
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ProductionFailureConfiguration {
        @Bean
        ProbeState productionProbeState() {
            return new ProbeState();
        }

        @Bean
        @Order(429)
        DemoPart recordProductionCheckpoint(ProbeState state, JdbcTemplate jdbc) {
            return new DemoPart() {
                @Override
                public String key() {
                    return "PRODUCTION-HISTORY-ROLLBACK-CHECKPOINT";
                }

                @Override
                public String title() {
                    return "Test-only checkpoint before Manufacturing production";
                }

                @Override
                public DemoCounts load(DemoLoadContext context) {
                    state.checkpointRuns.incrementAndGet();
                    state.movementsBeforeProduction = count(jdbc, "inventory_movement");
                    state.auditRowsBeforeProduction = count(jdbc, "organization_audit");
                    return DemoCounts.NONE;
                }
            };
        }

        private static int count(JdbcTemplate jdbc, String table) {
            return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
        }
    }
}