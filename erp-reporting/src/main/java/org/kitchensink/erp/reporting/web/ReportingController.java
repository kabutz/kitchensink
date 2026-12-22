// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.web;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.api.StandalonePrintView;
import org.kitchensink.erp.projects.api.ProjectStatus;
import org.kitchensink.erp.reporting.api.ProjectMarginReport;
import org.kitchensink.erp.reporting.internal.ProjectMarginCsv;
import org.kitchensink.erp.reporting.api.FinancialDashboard;
import org.kitchensink.erp.reporting.api.InventoryAgingReport;
import org.kitchensink.erp.reporting.api.OverdueBalancesReport;
import org.kitchensink.erp.reporting.api.ProcurementSpendReport;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.kitchensink.erp.reporting.api.ServiceSlaExposureReport;
import org.kitchensink.erp.reporting.api.WorkforceUtilizationDetailPage;
import org.kitchensink.erp.reporting.api.WorkforceUtilizationReport;
import org.kitchensink.erp.reporting.internal.FinancialDashboardCsv;
import org.kitchensink.erp.reporting.internal.InventoryAgingCsv;
import org.kitchensink.erp.reporting.internal.OverdueBalancesCsv;
import org.kitchensink.erp.reporting.internal.ProcurementSpendCsv;
import org.kitchensink.erp.reporting.internal.ServiceSlaExposureCsv;
import org.kitchensink.erp.reporting.internal.WorkforceUtilizationCsv;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/** Serves entity-authorized views and exports of public Reporting queries. */
@Controller
public class ReportingController {
    private record WorkforceUtilizationView(WorkforceUtilizationReport report,
                                            WorkforceUtilizationDetailPage detailPage) {}
    private final ReportingService reporting;
    private final PlatformService platform;

    /** Creates the reporting routes. */
    public ReportingController(ReportingService reporting, PlatformService platform) {
        this.reporting = reporting;
        this.platform = platform;
    }

    private ProjectMarginReport queryProjectMargin(HttpSession session, ProjectStatus status, int page) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        return reporting.projectMargin(actor, entityId, status, page);
    }

    /** Shows one administrator-authorized page of Projects margin estimates. */
    @GetMapping("/reporting/project-margin")
    public String projectMargin(@RequestParam(required = false) ProjectStatus status,
                                @RequestParam(defaultValue = "0") int page,
                                HttpSession session, Model model) {
        try {
            model.addAttribute("projectMarginReport", queryProjectMargin(session, status, page));
            model.addAttribute("projectStatuses", ProjectStatus.values());
            return "reporting/project-margin";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Downloads the same current page of Projects estimates shown by the report. */
    @GetMapping("/reporting/project-margin.csv")
    public ResponseEntity<String> exportProjectMargin(@RequestParam(required = false) ProjectStatus status,
                                                       @RequestParam(defaultValue = "0") int page,
                                                       HttpSession session) {
        try {
            ProjectMarginReport report = queryProjectMargin(session, status, page);
            return ResponseEntity.ok()
                    .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                    .cacheControl(CacheControl.noStore())
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                            .filename("project-margin.csv").build().toString())
                    .body(ProjectMarginCsv.render(report));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows a print-friendly rendering of the same Projects page and currency totals. */
    @StandalonePrintView
    @GetMapping("/reporting/project-margin/print")
    public String printProjectMargin(@RequestParam(required = false) ProjectStatus status,
                                     @RequestParam(defaultValue = "0") int page,
                                     HttpSession session, Model model) {
        try {
            model.addAttribute("projectMarginReport", queryProjectMargin(session, status, page));
            model.addAttribute("projectStatuses", ProjectStatus.values());
            return "reporting/project-margin-print";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows posted PO invoice/credit net spend with separate current commitments and receipt evidence. */
    @GetMapping("/reporting/procurement-spend")
    public String procurementSpend(@RequestParam(required = false) LocalDate fromDate,
                                   @RequestParam(required = false) LocalDate toDate,
                                   @RequestParam(defaultValue = "0") int page,
                                   HttpSession session, Model model) {
        try {
            model.addAttribute("procurementSpendReport", queryProcurementSpend(session, fromDate, toDate, page));
            return "reporting/procurement-spend";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Downloads the same posted-spend page and separate Procurement context shown by the report. */
    @GetMapping("/reporting/procurement-spend.csv")
    public ResponseEntity<String> exportProcurementSpend(@RequestParam(required = false) LocalDate fromDate,
                                                          @RequestParam(required = false) LocalDate toDate,
                                                          @RequestParam(defaultValue = "0") int page,
                                                          HttpSession session) {
        try {
            ProcurementSpendReport report = queryProcurementSpend(session, fromDate, toDate, page);
            return ResponseEntity.ok()
                    .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                    .cacheControl(CacheControl.noStore())
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                            .filename("procurement-spend.csv").build().toString())
                    .body(ProcurementSpendCsv.render(report));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows a print-friendly copy of the same posted-spend page and Procurement context. */
    @StandalonePrintView
    @GetMapping("/reporting/procurement-spend/print")
    public String printProcurementSpend(@RequestParam(required = false) LocalDate fromDate,
                                        @RequestParam(required = false) LocalDate toDate,
                                        @RequestParam(defaultValue = "0") int page,
                                        HttpSession session, Model model) {
        try {
            model.addAttribute("procurementSpendReport", queryProcurementSpend(session, fromDate, toDate, page));
            return "reporting/procurement-spend-print";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows the authorized workforce summary and one bounded employee detail page. */
    @GetMapping("/reporting/workforce-utilization")
    public String workforceUtilization(@RequestParam(required = false) LocalDate startsOn,
                                       @RequestParam(required = false) LocalDate endsOn,
                                       @RequestParam(defaultValue = "0") int page,
                                       HttpSession session, Model model) {
        try {
            addWorkforceUtilizationModel(queryWorkforceUtilization(session, startsOn, endsOn, page), model);
            return "reporting/workforce-utilization";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Downloads the same authorized summary and employee detail page shown by the report. */
    @GetMapping("/reporting/workforce-utilization.csv")
    public ResponseEntity<String> exportWorkforceUtilization(@RequestParam(required = false) LocalDate startsOn,
                                                              @RequestParam(required = false) LocalDate endsOn,
                                                              @RequestParam(defaultValue = "0") int page,
                                                              HttpSession session) {
        try {
            WorkforceUtilizationView view = queryWorkforceUtilization(session, startsOn, endsOn, page);
            return ResponseEntity.ok()
                    .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                    .cacheControl(CacheControl.noStore())
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                            .filename("workforce-utilization.csv").build().toString())
                    .body(WorkforceUtilizationCsv.render(view.report(), view.detailPage()));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows a print-friendly rendering of the same authorized summary and detail page. */
    @StandalonePrintView
    @GetMapping("/reporting/workforce-utilization/print")
    public String printWorkforceUtilization(@RequestParam(required = false) LocalDate startsOn,
                                            @RequestParam(required = false) LocalDate endsOn,
                                            @RequestParam(defaultValue = "0") int page,
                                            HttpSession session, Model model) {
        try {
            addWorkforceUtilizationModel(queryWorkforceUtilization(session, startsOn, endsOn, page), model);
            return "reporting/workforce-utilization-print";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows the administrator-only aggregate Service SLA report or its required date-range form. */
    @GetMapping("/reporting/service-sla")
    public String serviceSlaExposure(@RequestParam(required = false) LocalDate startsOn,
                                     @RequestParam(required = false) LocalDate endsOn,
                                     HttpSession session, Model model) {
        try {
            if (startsOn == null && endsOn == null) {
                Actor actor = actor(session);
                if (actor.role() != Actor.Role.ADMIN) {
                    throw new SecurityException("Only administrators may view Service SLA exposure.");
                }
                model.addAttribute("serviceSlaEntity", platform.legalEntity(actor, entityId(session)));
                return "reporting/service-sla";
            }
            ServiceSlaExposureReport report = queryServiceSlaExposure(session, startsOn, endsOn);
            model.addAttribute("serviceSlaReport", report);
            return "reporting/service-sla";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Downloads the same aggregate-only Service SLA report shown by the page. */
    @GetMapping("/reporting/service-sla.csv")
    public ResponseEntity<String> exportServiceSlaExposure(@RequestParam(required = false) LocalDate startsOn,
                                                            @RequestParam(required = false) LocalDate endsOn,
                                                            HttpSession session) {
        try {
            ServiceSlaExposureReport report = queryServiceSlaExposure(session, startsOn, endsOn);
            return ResponseEntity.ok()
                    .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                    .cacheControl(CacheControl.noStore())
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                            .filename("service-sla-exposure.csv").build().toString())
                    .body(ServiceSlaExposureCsv.render(report));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Renders a printable copy of the same aggregate-only Service SLA report. */
    @StandalonePrintView
    @GetMapping("/reporting/service-sla/print")
    public String printServiceSlaExposure(@RequestParam(required = false) LocalDate startsOn,
                                          @RequestParam(required = false) LocalDate endsOn,
                                          HttpSession session, Model model) {
        try {
            ServiceSlaExposureReport report = queryServiceSlaExposure(session, startsOn, endsOn);
            model.addAttribute("serviceSlaReport", report);
            return "reporting/service-sla-print";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows the authorized statements with date controls and export/print links. */
    @GetMapping("/reporting/financial-dashboard")
    public String financialDashboard(@RequestParam(required = false) LocalDate startsOn,
                                     @RequestParam(required = false) LocalDate endsOn,
                                     @RequestParam(required = false) LocalDate asOf,
                                     HttpSession session, Model model) {
        try {
            FinancialDashboard dashboard = query(session, startsOn, endsOn, asOf);
            addDashboardModel(dashboard, model);
            return "reporting/financial-dashboard";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Downloads the same authorized statements shown by the page. */
    @GetMapping("/reporting/financial-dashboard.csv")
    public ResponseEntity<String> exportFinancialDashboard(@RequestParam(required = false) LocalDate startsOn,
                                                            @RequestParam(required = false) LocalDate endsOn,
                                                            @RequestParam(required = false) LocalDate asOf,
                                                            HttpSession session) {
        try {
            FinancialDashboard dashboard = query(session, startsOn, endsOn, asOf);
            return ResponseEntity.ok()
                    .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                    .cacheControl(CacheControl.noStore())
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                            .filename("financial-dashboard.csv").build().toString())
                    .body(FinancialDashboardCsv.render(dashboard));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows a print-friendly rendering of the same authorized statement rows and totals. */
    @StandalonePrintView
    @GetMapping("/reporting/financial-dashboard/print")
    public String printFinancialDashboard(@RequestParam(required = false) LocalDate startsOn,
                                          @RequestParam(required = false) LocalDate endsOn,
                                          @RequestParam(required = false) LocalDate asOf,
                                          HttpSession session, Model model) {
        try {
            FinancialDashboard dashboard = query(session, startsOn, endsOn, asOf);
            addDashboardModel(dashboard, model);
            return "reporting/financial-dashboard-print";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }


    /** Shows the authorized inventory-aging assessment for the selected entity. */
    @GetMapping("/reporting/inventory-aging")
    public String inventoryAging(@RequestParam(required = false) LocalDate asOf,
                                 @RequestParam(defaultValue = "180") int daysSinceLastMovement,
                                 HttpSession session, Model model) {
        try {
            InventoryAgingReport report = queryInventoryAging(session, asOf, daysSinceLastMovement);
            model.addAttribute("agingReport", report);
            return "reporting/inventory-aging";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Downloads the same authorized inventory assessment shown by the page. */
    @GetMapping("/reporting/inventory-aging.csv")
    public ResponseEntity<String> exportInventoryAging(@RequestParam(required = false) LocalDate asOf,
                                                        @RequestParam(defaultValue = "180") int daysSinceLastMovement,
                                                        HttpSession session) {
        try {
            InventoryAgingReport report = queryInventoryAging(session, asOf, daysSinceLastMovement);
            return ResponseEntity.ok()
                    .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                    .cacheControl(CacheControl.noStore())
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                            .filename("inventory-aging.csv").build().toString())
                    .body(InventoryAgingCsv.render(report));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows a print-friendly rendering of the same authorized assessment. */
    @StandalonePrintView
    @GetMapping("/reporting/inventory-aging/print")
    public String printInventoryAging(@RequestParam(required = false) LocalDate asOf,
                                      @RequestParam(defaultValue = "180") int daysSinceLastMovement,
                                      HttpSession session, Model model) {
        try {
            InventoryAgingReport report = queryInventoryAging(session, asOf, daysSinceLastMovement);
            model.addAttribute("agingReport", report);
            return "reporting/inventory-aging-print";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows the authorized AR and AP aging buckets for the selected entity. */
    @GetMapping("/reporting/overdue-balances")
    public String overdueBalances(@RequestParam(required = false) LocalDate asOf,
                                  HttpSession session, Model model) {
        try {
            model.addAttribute("overdueReport", queryOverdueBalances(session, asOf));
            return "reporting/overdue-balances";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Downloads the same authorized AR and AP rows and totals shown by the page. */
    @GetMapping("/reporting/overdue-balances.csv")
    public ResponseEntity<String> exportOverdueBalances(@RequestParam(required = false) LocalDate asOf,
                                                         HttpSession session) {
        try {
            OverdueBalancesReport report = queryOverdueBalances(session, asOf);
            return ResponseEntity.ok()
                    .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                    .cacheControl(CacheControl.noStore())
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                            .filename("overdue-balances.csv").build().toString())
                    .body(OverdueBalancesCsv.render(report));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows a print-friendly rendering of the same authorized overdue rows and totals. */
    @StandalonePrintView
    @GetMapping("/reporting/overdue-balances/print")
    public String printOverdueBalances(@RequestParam(required = false) LocalDate asOf,
                                       HttpSession session, Model model) {
        try {
            model.addAttribute("overdueReport", queryOverdueBalances(session, asOf));
            return "reporting/overdue-balances-print";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    private FinancialDashboard query(HttpSession session, LocalDate startsOn, LocalDate endsOn, LocalDate asOf) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        LocalDate reportAsOf = asOf == null
                ? LocalDate.now(ZoneId.of(platform.entityTimeZone(actor, entityId))) : asOf;
        LocalDate reportStartsOn = startsOn == null ? reportAsOf.withDayOfYear(1) : startsOn;
        LocalDate reportEndsOn = endsOn == null ? reportAsOf : endsOn;
        return reporting.financialDashboard(actor, entityId, reportStartsOn, reportEndsOn, reportAsOf);
    }

    private InventoryAgingReport queryInventoryAging(HttpSession session, LocalDate asOf,
                                                       int daysSinceLastMovement) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        LocalDate reportAsOf = asOf == null
                ? LocalDate.now(ZoneId.of(platform.entityTimeZone(actor, entityId))) : asOf;
        return reporting.inventoryAging(actor, entityId, reportAsOf, daysSinceLastMovement);
    }

    private OverdueBalancesReport queryOverdueBalances(HttpSession session, LocalDate asOf) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        LocalDate reportAsOf = asOf == null
                ? LocalDate.now(ZoneId.of(platform.entityTimeZone(actor, entityId))) : asOf;
        return reporting.overdueBalances(actor, entityId, reportAsOf);
    }

    private WorkforceUtilizationView queryWorkforceUtilization(HttpSession session, LocalDate startsOn,
                                                               LocalDate endsOn, int page) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        ZoneId zone = ZoneId.of(platform.entityTimeZone(actor, entityId));
        LocalDate reportEndsOn = endsOn == null ? LocalDate.now(zone) : endsOn;
        LocalDate reportStartsOn = startsOn == null
                ? (reportEndsOn.isBefore(LocalDate.MIN.plusDays(6)) ? reportEndsOn : reportEndsOn.minusDays(6))
                : startsOn;
        WorkforceUtilizationReport report = reporting.workforceUtilization(actor, entityId,
                reportStartsOn, reportEndsOn);
        WorkforceUtilizationDetailPage detailPage = reporting.workforceUtilizationEmployeePage(actor, entityId,
                reportStartsOn, reportEndsOn, page, 50);
        return new WorkforceUtilizationView(report, detailPage);
    }

    private ServiceSlaExposureReport queryServiceSlaExposure(HttpSession session, LocalDate startsOn,
                                                              LocalDate endsOn) {
        return reporting.serviceSlaExposure(actor(session), entityId(session), startsOn, endsOn);
    }

    private ProcurementSpendReport queryProcurementSpend(HttpSession session, LocalDate fromDate,
                                                          LocalDate toDate, int page) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        ZoneId zone = ZoneId.of(platform.entityTimeZone(actor, entityId));
        LocalDate reportToDate = toDate == null ? LocalDate.now(zone) : toDate;
        LocalDate reportFromDate = fromDate == null ? reportToDate.withDayOfYear(1) : fromDate;
        return reporting.procurementSpend(actor, entityId, reportFromDate, reportToDate, page);
    }

    private static void addWorkforceUtilizationModel(WorkforceUtilizationView view, Model model) {
        model.addAttribute("utilizationReport", view.report());
        model.addAttribute("utilizationDetailPage", view.detailPage());
    }

    private static void addDashboardModel(FinancialDashboard dashboard, Model model) {
        model.addAttribute("dashboard", dashboard);
        boolean balanced = dashboard.balanceSheet().total().compareTo(BigDecimal.ZERO) == 0;
        model.addAttribute("balanceCheckStatus", balanced ? "Balanced" : "Out of balance");
    }

    private Actor actor(HttpSession session) {
        Object selected = session.getAttribute("persona");
        try {
            return platform.localActor(selected instanceof String value ? value : "viewer");
        } catch (IllegalArgumentException ex) {
            return platform.localActor("viewer");
        }
    }

    private static long entityId(HttpSession session) {
        Object value = session.getAttribute("entityId");
        return value instanceof Number number ? number.longValue() : 1L;
    }
}