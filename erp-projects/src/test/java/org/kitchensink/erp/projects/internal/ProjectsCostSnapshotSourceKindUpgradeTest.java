// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.internal;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.projects.api.ProjectCostSnapshot;
import org.kitchensink.erp.projects.api.ProjectCostSourceKind;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Upgrades legacy V17005 cost snapshots to the V17006 source-kind key and reloads them from a file database. */
class ProjectsCostSnapshotSourceKindUpgradeTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate START = LocalDate.of(2028, 2, 1);
    private static final LocalDate END = LocalDate.of(2028, 11, 30);

    @TempDir
    private Path temporaryDirectory;

    @Test
    void legacyRowsAreBackfilledByCostTypeAndSameIdsOfOtherKindsThenCoexist() {
        Path database = temporaryDirectory.resolve("projects-source-kind-upgrade");
        long entityId;
        long projectId;
        long taskId;
        try (ConfigurableApplicationContext context = open(database, "17005")) {
            PlatformService platform = context.getBean(PlatformService.class);
            CrmService crm = context.getBean(CrmService.class);
            ProjectsService projects = context.getBean(ProjectsService.class);
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            String code = "UP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
            platform.createLegalEntity(ADMIN, code, "Fictional upgrade entity", "EUR");
            entityId = platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
            long customerId = crm.createAccount(ADMIN, entityId, "CUS-UP", "Fictional upgrade customer",
                    AccountType.ORGANIZATION, null, "CUS-UP-ID", null);
            projectId = projects.createProject(ADMIN, entityId, "PRJ-UP", "Fictional upgrade project", customerId,
                    START, END, new BigDecimal("1250.00"), "upgrade-project");
            taskId = projects.addTask(ADMIN, entityId, projectId, "TSK-UP", "Fictional upgrade task", null,
                    START, END, new BigDecimal("8.00"));
            // Rows exactly as the pre-V17006 service wrote them (no source_kind column exists yet).
            legacy(jdbc, entityId, projectId, taskId, "TIME", 441, "WT-441", "EMP-EDU-01", "2.00", "90.00", null);
            legacy(jdbc, entityId, projectId, null, "EXPENSE", 502, "WC-502", null, null, "30.00", null);
        }
        try (ConfigurableApplicationContext context = open(database, null)) {
            ProjectsService projects = context.getBean(ProjectsService.class);
            List<ProjectCostSnapshot> upgraded = projects.searchCostSnapshots(ADMIN, entityId, projectId, 0, 10)
                    .entries();
            assertEquals(List.of(ProjectCostSourceKind.TIME_ENTRY, ProjectCostSourceKind.EXPENSE_CLAIM),
                    upgraded.stream().map(ProjectCostSnapshot::sourceKind).toList());
            // An expense claim may now reuse the legacy time entry's numeric ID; a same-kind duplicate may not.
            ProjectCostSnapshot sameId = projects.recordApprovedExpenseSnapshot(ADMIN, entityId, projectId, taskId,
                    ProjectCostSourceKind.EXPENSE_CLAIM, 441, 441, "WC-441", "TRAVEL", START.plusDays(3),
                    new BigDecimal("12.00"), "EUR", "WC-441", "ADMIN-EDU", "upgrade-expense");
            assertThrows(IllegalArgumentException.class, () -> projects.recordApprovedExpenseSnapshot(ADMIN,
                    entityId, projectId, taskId, ProjectCostSourceKind.EXPENSE_CLAIM, 502, 502, "WC-502",
                    "TRAVEL", START.plusDays(3), new BigDecimal("12.00"), "EUR", "WC-502", "ADMIN-EDU",
                    "upgrade-duplicate"));
            assertEquals(3, projects.searchCostSnapshots(ADMIN, entityId, projectId, 0, 10).entries().size());
            assertEquals(ProjectCostSourceKind.EXPENSE_CLAIM, sameId.sourceKind());
        }
        try (ConfigurableApplicationContext context = open(database, null)) {
            List<ProjectCostSnapshot> reloaded = context.getBean(ProjectsService.class)
                    .searchCostSnapshots(ADMIN, entityId, projectId, 0, 10).entries();
            assertEquals(List.of(ProjectCostSourceKind.TIME_ENTRY, ProjectCostSourceKind.EXPENSE_CLAIM,
                    ProjectCostSourceKind.EXPENSE_CLAIM), reloaded.stream().map(ProjectCostSnapshot::sourceKind)
                    .toList());
        }
    }

    private static void legacy(JdbcTemplate jdbc, long entityId, long projectId, Long taskId, String type,
                               long sourceId, String reference, String resource, String quantity, String amount,
                               Long corrects) {
        jdbc.update("""
                INSERT INTO projects_cost_snapshot (entity_id, project_id, task_id, cost_type, source_module,
                    source_document_id, source_line_id, source_reference, resource_reference, description,
                    service_date, quantity, amount, currency, corrects_snapshot_id, approval_reference,
                    approved_by, idempotency_key, created_by, created_at)
                VALUES (?, ?, ?, ?, 'WORKFORCE', ?, ?, ?, ?, 'Legacy', ?, ?, ?, 'EUR', ?, ?, 'ADMIN-EDU', ?, 'admin',
                    CURRENT_TIMESTAMP)
                """, entityId, projectId, taskId, type, sourceId, sourceId, reference, resource,
                START.plusDays(2), quantity == null ? null : new BigDecimal(quantity), new BigDecimal(amount),
                corrects, reference, "legacy-" + sourceId);
    }

    private ConfigurableApplicationContext open(Path database, String target) {
        List<String> arguments = new ArrayList<>(List.of(
                "--spring.datasource.url=jdbc:h2:file:" + database.toAbsolutePath(),
                "--spring.datasource.username=sa",
                "--spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                        + "classpath:META-INF/kitchensink/crm/db/migration,"
                        + "classpath:META-INF/kitchensink/projects/db/migration",
                "--spring.aop.proxy-target-class=false", "--spring.main.banner-mode=off"));
        if (target != null) {
            arguments.add("--spring.flyway.target=" + target);
        }
        return new SpringApplicationBuilder(ProjectsTestApplication.class)
                .web(WebApplicationType.NONE).run(arguments.toArray(String[]::new));
    }
}
