// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.projects.api.ProjectStatus;
import org.kitchensink.erp.projects.api.ProjectCostSourceKind;
import org.kitchensink.erp.projects.api.ProjectTaskStatus;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.projects.api.ProjectCostSummary;
import org.kitchensink.erp.projects.api.Project;
import org.kitchensink.erp.reporting.api.ProjectMarginCurrencyTotal;
import org.kitchensink.erp.reporting.api.ProjectMarginReport;
import org.kitchensink.erp.reporting.api.ProjectMarginRow;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.kitchensink.erp.risk.api.RiskService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

/** Verifies Project-owned estimates, per-currency totals, paging and Reporting access controls. */
@SpringBootTest(classes = ReportingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:reporting_project_margin_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/projects/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class ReportingProjectMarginTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate START = LocalDate.of(2028, 2, 1);
    private static final LocalDate END = LocalDate.of(2028, 11, 30);
    private static final AtomicInteger ENTITY_SEQUENCE = new AtomicInteger();
    private static final AtomicInteger REFERENCE_SEQUENCE = new AtomicInteger();
    private static final AtomicInteger SOURCE_SEQUENCE = new AtomicInteger();

    @Autowired private MockMvc mockMvc;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private ProjectsService projects;
    @Autowired private ReportingService reporting;
    @Autowired private RiskService risk;

    /** Clears interactions from previous tests sharing this Spring context. */
    @BeforeEach
    void resetRiskService() {
        reset(risk);
    }

    /** Reports Projects' exact budget, cost, variance, remaining, accepted amount and margin values. */
    @Test
    void preservesOwnerSummariesAndKeepsCurrenciesSeparate() {
        long euroEntity = createEntity("EUR");
        long euroCustomer = createCustomer(euroEntity);
        long lossProject = createProject(euroEntity, euroCustomer, "Cost-only margin project",
                new BigDecimal("1250.00"));
        recordExpense(euroEntity, lossProject, new BigDecimal("520.00"), "EUR");
        long marginProject = createProject(euroEntity, euroCustomer, "Accepted milestone project",
                new BigDecimal("1000.00"));
        recordExpense(euroEntity, marginProject, new BigDecimal("200.00"), "EUR");
        acceptMilestone(euroEntity, marginProject, new BigDecimal("900.00"));
        long zeroProject = createProject(euroEntity, euroCustomer, "Zero activity project", BigDecimal.ZERO);

        ProjectMarginReport euroReport = reporting.projectMargin(ADMIN, euroEntity, null, 0);

        assertEquals(3, euroReport.rows().size());
        assertEquals(100, euroReport.pageSize());
        assertFalse(euroReport.hasNext());
        assertFalse(euroReport.hasPrevious());
        ProjectMarginRow loss = rowFor(euroReport, lossProject);
        assertEquals(projects.costSummary(ADMIN, euroEntity, lossProject), loss.costSummary());
        assertEquals(new BigDecimal("1250.00"), loss.costSummary().budgetAmount());
        assertEquals(new BigDecimal("520.00"), loss.costSummary().approvedCostAmount());
        assertEquals(new BigDecimal("-730.00"), loss.costSummary().budgetVariance());
        assertEquals(new BigDecimal("730.00"), loss.costSummary().remainingBudget());
        assertEquals(BigDecimal.ZERO.setScale(2), loss.costSummary().acceptedMilestoneAmount());
        assertEquals(new BigDecimal("-520.00"), loss.costSummary().estimatedMargin());

        ProjectMarginRow margin = rowFor(euroReport, marginProject);
        assertEquals(projects.costSummary(ADMIN, euroEntity, marginProject), margin.costSummary());
        assertEquals(new BigDecimal("900.00"), margin.costSummary().acceptedMilestoneAmount());
        assertEquals(new BigDecimal("700.00"), margin.costSummary().estimatedMargin());
        assertEquals(projects.costSummary(ADMIN, euroEntity, zeroProject),
                rowFor(euroReport, zeroProject).costSummary());

        ProjectMarginCurrencyTotal euroTotal = euroReport.currencyTotals().getFirst();
        assertEquals("EUR", euroTotal.currency());
        assertEquals(new BigDecimal("2250.00"), euroTotal.budgetAmount());
        assertEquals(new BigDecimal("720.00"), euroTotal.approvedCostAmount());
        assertEquals(new BigDecimal("-1530.00"), euroTotal.budgetVariance());
        assertEquals(new BigDecimal("1530.00"), euroTotal.remainingBudget());
        assertEquals(new BigDecimal("900.00"), euroTotal.acceptedMilestoneAmount());
        assertEquals(new BigDecimal("180.00"), euroTotal.estimatedMargin());

        long poundEntity = createEntity("GBP");
        long poundCustomer = createCustomer(poundEntity);
        long poundProject = createProject(poundEntity, poundCustomer, "Pound project", new BigDecimal("1000.00"));
        recordExpense(poundEntity, poundProject, new BigDecimal("250.00"), "GBP");
        acceptMilestone(poundEntity, poundProject, new BigDecimal("800.00"));

        ProjectMarginReport poundReport = reporting.projectMargin(ADMIN, poundEntity, null, 0);

        assertEquals(1, poundReport.rows().size());
        assertEquals(poundProject, poundReport.rows().getFirst().project().id());
        assertEquals("GBP", poundReport.currencyTotals().getFirst().currency());
        assertEquals(new BigDecimal("550.00"), poundReport.currencyTotals().getFirst().estimatedMargin());
        assertFalse(poundReport.rows().stream().anyMatch(row -> row.project().entityId() == euroEntity));
    }

    /** Keeps stable Projects pages at or below 100 rows and returns every project exactly once. */
    @Test
    void pagesOneHundredAndOneProjectsWithoutDuplicates() {
        long entityId = createEntity("EUR");
        long customerId = createCustomer(entityId);
        for (int index = 0; index < 101; index++) {
            createProject(entityId, customerId, "Paging project " + index, new BigDecimal("10.00"));
        }

        ProjectMarginReport first = reporting.projectMargin(ADMIN, entityId, ProjectStatus.ACTIVE, 0);
        ProjectMarginReport second = reporting.projectMargin(ADMIN, entityId, ProjectStatus.ACTIVE, 1);

        assertEquals(100, first.rows().size());
        assertEquals(100, first.pageSize());
        assertTrue(first.hasNext());
        assertFalse(first.hasPrevious());
        assertEquals(1, second.rows().size());
        assertFalse(second.hasNext());
        assertTrue(second.hasPrevious());
        assertEquals(101, first.rows().size() + second.rows().size());
        Set<Long> projectIds = new HashSet<>();
        first.rows().forEach(row -> assertTrue(projectIds.add(row.project().id())));
        second.rows().forEach(row -> assertTrue(projectIds.add(row.project().id())));
        assertEquals(101, projectIds.size());
        assertEquals(new BigDecimal("1000.00"), first.currencyTotals().getFirst().budgetAmount());
        assertEquals(new BigDecimal("10.00"), second.currencyTotals().getFirst().budgetAmount());
        assertThrows(IllegalArgumentException.class, () -> reporting.projectMargin(ADMIN, entityId, null, -1));
        assertThrows(IllegalArgumentException.class, () -> reporting.projectMargin(ADMIN, entityId, null, 1001));
        assertThrows(IllegalArgumentException.class, () -> reporting.projectMargin(ADMIN, 0, null, 0));
        assertThrows(SecurityException.class, () -> reporting.projectMargin(null, entityId, null, 0));
    }

    /** Rejects invalid page shapes, duplicate or foreign Projects rows, and incompatible currency/status values. */
    @Test
    void reportValueObjectsRejectOutOfScopeRowsAndPages() {
        long entityId = createEntity("EUR");
        long customerId = createCustomer(entityId);
        long projectId = createProject(entityId, customerId, "Value contract project", new BigDecimal("100.00"));
        ProjectMarginReport valid = reporting.projectMargin(ADMIN, entityId, ProjectStatus.ACTIVE, 0);
        ProjectMarginRow row = valid.rows().getFirst();
        Project project = row.project();
        ProjectCostSummary summary = row.costSummary();
        LegalEntity invalidEntity = new LegalEntity(0, "INVALID", "Invalid", "EUR");

        assertThrows(IllegalArgumentException.class,
                () -> new ProjectMarginReport(invalidEntity, null, 0, 100, false, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new ProjectMarginReport(valid.entity(), null, -1, 100, false, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new ProjectMarginReport(valid.entity(), null, 1001, 100, false, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new ProjectMarginReport(valid.entity(), null, 0, 0, false, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new ProjectMarginReport(valid.entity(), null, 0, 101, false, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new ProjectMarginReport(valid.entity(), null, 0, 1, false, List.of(row, row)));
        assertThrows(IllegalArgumentException.class,
                () -> new ProjectMarginReport(valid.entity(), null, 0, 2, false, List.of(row, row)));
        ProjectCostSummary otherCurrency = new ProjectCostSummary(summary.budgetAmount(),
                summary.approvedCostAmount(), summary.budgetVariance(), summary.remainingBudget(),
                summary.acceptedMilestoneAmount(), summary.estimatedMargin(), summary.snapshotCount(), "GBP");
        assertThrows(IllegalArgumentException.class, () -> new ProjectMarginReport(valid.entity(), null,
                0, 100, false, List.of(new ProjectMarginRow(project, otherCurrency))));
        long foreignEntityId = createEntity("GBP");
        long foreignCustomerId = createCustomer(foreignEntityId);
        long foreignProjectId = createProject(foreignEntityId, foreignCustomerId,
                "Foreign entity fixture", BigDecimal.ZERO);
        Project foreignProject = projects.project(ADMIN, foreignEntityId, foreignProjectId);
        assertTrue(projectId > 0);
        assertThrows(IllegalArgumentException.class, () -> new ProjectMarginReport(valid.entity(), null,
                0, 100, false, List.of(new ProjectMarginRow(foreignProject,
                        projects.costSummary(ADMIN, foreignProject.entityId(), foreignProject.id())))));
        Project wrongStatus = new Project(project.id(), project.entityId(), project.reference(), project.name(),
                project.customerAccountId(), project.customerReference(), project.customerName(),
                project.startsOn(), project.endsOn(), project.budgetAmount(), project.currency(), null,
                project.createdAt(), project.baselineBudgetAmount(), project.baselineEndsOn());
        assertThrows(IllegalArgumentException.class, () -> new ProjectMarginReport(valid.entity(),
                ProjectStatus.ACTIVE, 0, 100, false, List.of(new ProjectMarginRow(wrongStatus, summary))));
        assertThrows(IllegalArgumentException.class, () -> new ProjectMarginCurrencyTotal(" ",
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
    }

    /** Renders the selected entity's project estimates in HTML, print and matching-page CSV. */
    @Test
    void rendersSelectedPageAndDeniesNonAdministratorAcrossAllRoutes() throws Exception {
        long selectedEntity = createEntity("EUR");
        long otherEntity = createEntity("GBP");
        platform.setViewerEntityAccess(ADMIN, selectedEntity, true);
        long customerId = createCustomer(selectedEntity);
        String formulaName = "=SUM(1,1), <script>alert(1)</script>";
        long projectId = createProject(selectedEntity, customerId, formulaName, new BigDecimal("1250.00"));
        recordExpense(selectedEntity, projectId, new BigDecimal("520.00"), "EUR");
        MockHttpSession adminSession = session("admin", selectedEntity);

        String page = mockMvc.perform(get("/reporting/project-margin")
                        .session(adminSession)
                        .param("entityId", Long.toString(otherEntity))
                        .param("status", "ACTIVE")
                        .param("page", "0"))
                .andExpect(status().isOk())
                .andExpect(view().name("reporting/project-margin"))
                .andReturn().getResponse().getContentAsString();
        String csv = mockMvc.perform(get("/reporting/project-margin.csv")
                        .session(adminSession)
                        .param("entityId", Long.toString(otherEntity))
                        .param("status", "ACTIVE")
                        .param("page", "0"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andReturn().getResponse().getContentAsString();
        String print = mockMvc.perform(get("/reporting/project-margin/print")
                        .session(adminSession)
                        .param("status", "ACTIVE")
                        .param("page", "0"))
                .andExpect(status().isOk())
                .andExpect(view().name("reporting/project-margin-print"))
                .andReturn().getResponse().getContentAsString();

        assertTrue(page.contains("PRJ-MARGIN-"));
        assertTrue(page.contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
        assertFalse(page.contains("<script>alert(1)</script>"));
        assertTrue(page.contains("Customer margin"));
        assertTrue(page.contains("ACTIVE"));
        assertTrue(page.contains("1250.00"));
        assertTrue(page.contains("520.00"));
        assertTrue(page.contains("-730.00"));
        assertTrue(page.contains("-520.00"));
        assertTrue(page.contains("Current page totals by currency"));
        assertTrue(page.contains("not accounting profit"));
        assertTrue(csv.contains("statusFilter,page,pageSize,hasNext"));
        assertEquals(1, csv.lines().filter(line -> line.startsWith("PROJECT,")).count());
        assertEquals(1, csv.lines().filter(line -> line.startsWith("CURRENCY_TOTAL,")).count());
        assertEquals(List.of(20, 20, 20, 20),
                csv.lines().map(ReportingProjectMarginTest::csvColumnCount).toList());
        assertTrue(csv.contains("\"'=SUM(1,1), <script>alert(1)</script>\""));
        assertTrue(csv.contains("-730.00"));
        assertTrue(csv.contains("-520.00"));
        assertTrue(print.contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
        assertTrue(print.contains("-730.00"));
        assertTrue(print.contains("-520.00"));

        MockHttpSession viewerSession = session("viewer", selectedEntity);
        for (String path : List.of("/reporting/project-margin", "/reporting/project-margin.csv",
                "/reporting/project-margin/print")) {
            mockMvc.perform(get(path).session(viewerSession).param("page", "0"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get(path).session(adminSession).param("page", "-1"))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(get("/reporting/project-margin").session(adminSession).param("page", "1001"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/reporting/project-margin").session(adminSession).param("status", "UNKNOWN"))
                .andExpect(status().isBadRequest());
    }

    /** An entity without projects renders an empty page and no fabricated currency totals. */
    @Test
    void emptyEntityHasNoProjectsOrTotals() {
        long entityId = createEntity("USD");

        ProjectMarginReport report = reporting.projectMargin(ADMIN, entityId, null, 0);

        assertTrue(report.rows().isEmpty());
        assertTrue(report.currencyTotals().isEmpty());
        assertFalse(report.hasNext());
        String csv = ProjectMarginCsv.render(report);
        assertEquals(0, csv.lines().filter(line -> line.startsWith("PROJECT,")).count());
        assertEquals(0, csv.lines().filter(line -> line.startsWith("CURRENCY_TOTAL,")).count());
        assertTrue(csv.contains("REPORT,"));
    }

    /** Guards project-margin CSV against spreadsheet formulas and malformed text cells. */
    @Test
    void projectMarginCsvEscapesFormulaAndControlPrefixes() {
        assertEquals("\"plain text\"", ProjectMarginCsv.text("plain text"));
        assertEquals("\"\"", ProjectMarginCsv.text(""));
        assertEquals("\"\"", ProjectMarginCsv.text(null));
        assertEquals("\"'=SUM(1,1)\"", ProjectMarginCsv.text("=SUM(1,1)"));
        for (String prefix : List.of("+", "-", "@")) {
            assertEquals("\"'" + prefix + "1\"", ProjectMarginCsv.text(prefix + "1"));
        }
        assertEquals("\"'  =SUM(1,1)\"", ProjectMarginCsv.text("  =SUM(1,1)"));
        assertEquals("\"'\tformula\"", ProjectMarginCsv.text("\tformula"));
        assertEquals("\"'\uFEFF=SUM(1,1)\"", ProjectMarginCsv.text("\uFEFF=SUM(1,1)"));
        assertEquals("\"a\"\"b\"", ProjectMarginCsv.text("a\"b"));
        assertThrows(NullPointerException.class, () -> ProjectMarginCsv.render(null));
    }

    /** Creates one legal entity through the Platform service. */
    private long createEntity(String currency) {
        String code = "MARGIN-" + currency + "-" + ENTITY_SEQUENCE.incrementAndGet();
        platform.createLegalEntity(ADMIN, code, "Margin test entity " + code, currency);
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow().id();
    }

    /** Creates a same-entity customer through the CRM owner service. */
    private long createCustomer(long entityId) {
        String reference = reference("CUS");
        return crm.createAccount(ADMIN, entityId, reference, "Customer margin " + reference,
                AccountType.ORGANIZATION, null, reference + "-ID", null);
    }

    /** Creates one project with a deterministic entity-scoped idempotency key. */
    private long createProject(long entityId, long customerId, String name, BigDecimal budget) {
        String reference = reference("PRJ-MARGIN");
        return projects.createProject(ADMIN, entityId, reference, name, customerId, START, END, budget,
                "reporting-project:" + reference);
    }

    /** Records a Projects-owned snapshot through its public approved-expense contract. */
    private void recordExpense(long entityId, long projectId, BigDecimal amount, String currency) {
        int sourceId = SOURCE_SEQUENCE.incrementAndGet();
        projects.recordApprovedExpenseSnapshot(ADMIN, entityId, projectId, null, ProjectCostSourceKind.EXPENSE_CLAIM, sourceId, 1,
                "WFEX-REPORT-" + sourceId, "TRAVEL", START.plusDays(3), amount, currency,
                "WF-APP-REPORT-" + sourceId, "ADMIN-EDU", "reporting-expense:" + sourceId);
    }

    /** Accepts a milestone after completing its linked task with the fixed Projects clock. */
    private void acceptMilestone(long entityId, long projectId, BigDecimal billingAmount) {
        long taskId = projects.addTask(ADMIN, entityId, projectId, reference("TSK-MARGIN"),
                "Milestone delivery task", null, START, START.plusDays(4), BigDecimal.ONE);
        projects.changeTaskStatus(ADMIN, entityId, projectId, taskId, ProjectTaskStatus.IN_PROGRESS);
        projects.changeTaskStatus(ADMIN, entityId, projectId, taskId, ProjectTaskStatus.COMPLETE);
        long milestoneId = projects.createMilestone(ADMIN, entityId, projectId, reference("MIL-MARGIN"),
                "Accepted project milestone", START.plusDays(2), billingAmount);
        projects.linkMilestoneTask(ADMIN, entityId, projectId, milestoneId, taskId);
        projects.acceptMilestone(ADMIN, entityId, projectId, milestoneId, START.plusDays(5),
                "Fictional milestone acceptance", "reporting-milestone:" + milestoneId);
    }

    /** Finds the immutable row for one project in a page. */
    private static ProjectMarginRow rowFor(ProjectMarginReport report, long projectId) {
        return report.rows().stream().filter(row -> row.project().id() == projectId).findFirst().orElseThrow();
    }

    /** Generates readable, unique uppercase owner references. */
    private static String reference(String prefix) {
        return prefix + "-" + REFERENCE_SEQUENCE.incrementAndGet();
    }

    private static int csvColumnCount(String record) {
        int columns = 1;
        boolean quoted = false;
        for (int index = 0; index < record.length(); index++) {
            char character = record.charAt(index);
            if (character == '"') {
                if (quoted && index + 1 < record.length() && record.charAt(index + 1) == '"') {
                    index++;
                } else {
                    quoted = !quoted;
                }
            } else if (character == ',' && !quoted) {
                columns++;
            }
        }
        assertFalse(quoted);
        return columns;
    }

    /** Creates a local persona and selected-entity session for Reporting routes. */
    private static MockHttpSession session(String persona, long entityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", persona);
        session.setAttribute("entityId", entityId);
        return session;
    }
}