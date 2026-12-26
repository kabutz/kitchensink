// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.demodata.api.DemoDataService;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.*;

/** Proves transactional source rollback and restart behavior after a later part failure. */
class ManufacturingSourceCostRollbackTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate END = LocalDate.of(2025, 11, 15);

    static final class ProbeState {
        private final AtomicBoolean failBeforeSourceOnce = new AtomicBoolean(true);
        private final AtomicBoolean failAfterSourceOnce = new AtomicBoolean(true);
        private final AtomicInteger auditRowsBeforeFailure = new AtomicInteger(-1);
        private final AtomicInteger auditRowsAfterSourceCommit = new AtomicInteger(-1);
    }

    @Test
    void sourcePartFailureRollsBackAndLaterPartRetrySkipsCommittedSourceEffects() {
        try (var context = new SpringApplicationBuilder(DemoDataTestApplication.class,
                SourceCostFailureConfiguration.class).web(WebApplicationType.NONE)
                .properties("spring.datasource.url=jdbc:h2:mem:source-cost-retry;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=1000",
                        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
                        "spring.flyway.locations=" + DemoDataTinyTest.LOCATIONS,
                        "spring.aop.proxy-target-class=false", "kitchensink.demo.allow-tiny=true").run()) {
            DemoDataService demo = context.getBean(DemoDataService.class);
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            ProbeState probe = context.getBean(ProbeState.class);
            PlatformService platform = context.getBean(PlatformService.class);
            WorkforceService workforce = context.getBean(WorkforceService.class);
            PayablesService payables = context.getBean(PayablesService.class);

            assertThrows(IllegalStateException.class, () -> demo.seed(ADMIN, DemoProfile.TINY, END));

            var manufacturing = platform.legalEntities(ADMIN).stream()
                    .filter(entity -> entity.code().equals("DEMO-MFG")).findFirst().orElseThrow();
            String loadFailure = jdbc.queryForObject("SELECT failure FROM demo_load WHERE id = 1", String.class);
            assertTrue(loadFailure.contains("Injected failure after source-cost postings."), loadFailure);
            assertEquals(probe.auditRowsBeforeFailure.get(), auditRows(jdbc),
                    "audit records from the failed source transaction are rolled back");
            assertTrue(workforce.timeEntries(ADMIN, manufacturing.id()).stream()
                    .noneMatch(entry -> entry.reference().startsWith(ManufacturingSourceCostPart.TIME_REFERENCE_PREFIX)));
            assertTrue(workforce.payrollRuns(ADMIN, manufacturing.id()).isEmpty());
            assertEquals(0, postedOverheadCount(payables, manufacturing.id()),
                    "no source invoice survives: " + postedOverheadDetails(payables, manufacturing.id()));
            assertEquals("PENDING", jdbc.queryForObject("SELECT status FROM demo_load_part WHERE part_key = ?",
                    String.class, ManufacturingSourceCostPart.PART_KEY));

            assertThrows(IllegalStateException.class, () -> demo.seed(ADMIN, DemoProfile.TINY, END));
            assertEquals(24, workforce.payrollRuns(ADMIN, manufacturing.id()).size());
            assertEquals(3, postedOverheadCount(payables, manufacturing.id()));
            assertEquals("COMPLETE", jdbc.queryForObject("SELECT status FROM demo_load_part WHERE part_key = ?",
                    String.class, ManufacturingSourceCostPart.PART_KEY));

            var run = demo.seed(ADMIN, DemoProfile.TINY, END);
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM demo_load_part WHERE part_key = ? "
                    + "AND status = 'COMPLETE'", Integer.class, ManufacturingSourceCostPart.PART_KEY));
            ManufacturingSourceCostAssertions.assertHistory(ADMIN, run, platform,
                    context.getBean(AccountingService.class), workforce, payables);
        }
    }

    private static int postedOverheadCount(PayablesService payables, long entityId) {
        return (int) payables.searchInvoices(ADMIN, entityId, ManufacturingSourceCostPart.OVERHEAD_REFERENCE_PREFIX,
                        PayableInvoiceStatus.POSTED, 0, 100).entries().stream()
                .filter(invoice -> invoice.reference().startsWith(ManufacturingSourceCostPart.OVERHEAD_REFERENCE_PREFIX))
                .count();
    }

    private static List<String> postedOverheadDetails(PayablesService payables, long entityId) {
        return payables.searchInvoices(ADMIN, entityId, ManufacturingSourceCostPart.OVERHEAD_REFERENCE_PREFIX,
                        null, 0, 100).entries().stream()
                .filter(invoice -> invoice.reference().startsWith(ManufacturingSourceCostPart.OVERHEAD_REFERENCE_PREFIX))
                .map(invoice -> invoice.reference() + ":" + invoice.status() + ":" + invoice.journalId())
                .toList();
    }

    private static int auditRows(JdbcTemplate jdbc) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class SourceCostFailureConfiguration {
        @Bean
        ProbeState sourceCostProbeState() {
            return new ProbeState();
        }

        @Bean
        @Order(424)
        DemoPart failAfterSourceCostOnce(ManufacturingSourceCostPart sourceCost, ProbeState state,
                                         JdbcTemplate jdbc) {
            return new DemoPart() {
                @Override
                public String key() {
                    return "SOURCE-COST-ROLLBACK-PROBE";
                }

                @Override
                public String title() {
                    return "Test-only failure around Manufacturing source costs";
                }

                @Override
                public DemoCounts load(DemoLoadContext context) {
                    if (state.failBeforeSourceOnce.compareAndSet(true, false)) {
                        state.auditRowsBeforeFailure.set(auditRows(jdbc));
                        sourceCost.load(context);
                        throw new IllegalStateException("Injected failure after source-cost postings.");
                    }
                    return DemoCounts.NONE;
                }
            };
        }

        @Bean
        @Order(426)
        DemoPart failAfterSourcePartOnce(ProbeState state, JdbcTemplate jdbc) {
            return new DemoPart() {
                @Override
                public String key() {
                    return "SOURCE-COST-LATER-PART-PROBE";
                }

                @Override
                public String title() {
                    return "Test-only failure after committed Manufacturing source costs";
                }

                @Override
                public DemoCounts load(DemoLoadContext context) {
                    if (state.failAfterSourceOnce.compareAndSet(true, false)) {
                        state.auditRowsAfterSourceCommit.set(auditRows(jdbc));
                        throw new IllegalStateException("Injected later-part failure after source commit.");
                    }
                    if (state.auditRowsAfterSourceCommit.get() != auditRows(jdbc)) {
                        throw new IllegalStateException("The completed source part appended duplicate audit events.");
                    }
                    return DemoCounts.NONE;
                }
            };
        }
    }
}