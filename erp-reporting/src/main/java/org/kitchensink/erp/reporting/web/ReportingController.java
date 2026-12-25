// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.web;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.api.StandalonePrintView;
import org.kitchensink.erp.projects.api.ProjectStatus;
import org.kitchensink.erp.reporting.api.FinancialDashboard;
import org.kitchensink.erp.reporting.api.CashConversionCycleReport;
import org.kitchensink.erp.reporting.api.InventoryAgingReport;
import org.kitchensink.erp.reporting.api.InventoryTurnsReport;
import org.kitchensink.erp.reporting.api.ManufacturingYieldReport;
import org.kitchensink.erp.reporting.api.OverdueBalancesReport;
import org.kitchensink.erp.reporting.api.ProcurementSpendReport;
import org.kitchensink.erp.reporting.api.ProjectMarginReport;
import org.kitchensink.erp.reporting.api.QualityDefectReport;
import org.kitchensink.erp.reporting.api.QualityDefectReportStatus;
import org.kitchensink.erp.reporting.api.QuoteConversionOrderPage;
import org.kitchensink.erp.reporting.api.QuoteConversionReport;
import org.kitchensink.erp.reporting.api.RecurringRevenueReport;
import org.kitchensink.erp.reporting.api.RecurringRevenueReportRequest;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.kitchensink.erp.reporting.api.SalesChannelCustomerProductReport;
import org.kitchensink.erp.reporting.api.SalesChannelCustomerProductReportRequest;
import org.kitchensink.erp.reporting.api.ServiceSlaExposureReport;
import org.kitchensink.erp.reporting.api.WorkforceUtilizationDetailPage;
import org.kitchensink.erp.reporting.api.WorkforceUtilizationReport;
import org.kitchensink.erp.reporting.internal.FinancialDashboardCsv;
import org.kitchensink.erp.reporting.internal.CashConversionCycleCsv;
import org.kitchensink.erp.reporting.internal.InventoryAgingCsv;
import org.kitchensink.erp.reporting.internal.InventoryTurnsCsv;
import org.kitchensink.erp.reporting.internal.ManufacturingYieldCsv;
import org.kitchensink.erp.reporting.internal.OverdueBalancesCsv;
import org.kitchensink.erp.reporting.internal.ProcurementSpendCsv;
import org.kitchensink.erp.reporting.internal.ProjectMarginCsv;
import org.kitchensink.erp.reporting.internal.QualityDefectCsv;
import org.kitchensink.erp.reporting.internal.QuoteConversionCsv;
import org.kitchensink.erp.reporting.internal.RecurringRevenueCsv;
import org.kitchensink.erp.reporting.internal.SalesChannelCustomerProductCsv;
import org.kitchensink.erp.reporting.internal.ServiceSlaExposureCsv;
import org.kitchensink.erp.reporting.internal.WorkforceUtilizationCsv;
import org.springframework.beans.factory.annotation.Qualifier;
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
    private record QuoteConversionQuery(LocalDate acceptedFrom, LocalDate acceptedThrough,
                                        Instant asOf, LocalDateTime asOfUtc) {}
    private record WorkforceUtilizationView(WorkforceUtilizationReport report,
                                            WorkforceUtilizationDetailPage detailPage) {}
    private static final int SALES_REPORT_PAGE_SIZE = 25;
    private final ReportingService reporting;
    private final PlatformService platform;
    private final Clock reportingClock;

    /** Creates the reporting routes. */
    public ReportingController(ReportingService reporting, PlatformService platform,
                               @Qualifier("reportingClock") Clock reportingClock) {
        this.reporting = reporting;
        this.platform = platform;
        this.reportingClock = reportingClock;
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

    /** Shows submitted order intake, posted Sales net, and physical returns for one administrator-selected entity. */
    @GetMapping("/reporting/sales-channel-customer-product")
    public String salesChannelCustomerProduct(@RequestParam(required = false) LocalDate startsOn,
            @RequestParam(required = false) LocalDate endsOn, @RequestParam(defaultValue = "0") int page,
            @RequestParam(required = false) Instant generatedAt,
            @RequestParam(required = false) String cohortSnapshotToken,
            @RequestParam(required = false) String adjustmentSnapshotToken,
            @RequestParam(required = false) String receivedReturnSnapshotToken,
            HttpSession session, Model model) {
        try {
            model.addAttribute("salesReport", querySalesChannelCustomerProduct(session, startsOn, endsOn, page,
                    generatedAt, cohortSnapshotToken, adjustmentSnapshotToken, receivedReturnSnapshotToken));
            return "reporting/sales-channel-customer-product";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Downloads the same aggregate Sales result and selected detail pages shown by the report. */
    @GetMapping("/reporting/sales-channel-customer-product.csv")
    public ResponseEntity<String> exportSalesChannelCustomerProduct(@RequestParam(required = false) LocalDate startsOn,
            @RequestParam(required = false) LocalDate endsOn, @RequestParam(defaultValue = "0") int page,
            @RequestParam(required = false) Instant generatedAt,
            @RequestParam(required = false) String cohortSnapshotToken,
            @RequestParam(required = false) String adjustmentSnapshotToken,
            @RequestParam(required = false) String receivedReturnSnapshotToken, HttpSession session) {
        try {
            SalesChannelCustomerProductReport report = querySalesChannelCustomerProduct(session, startsOn, endsOn,
                    page, generatedAt, cohortSnapshotToken, adjustmentSnapshotToken, receivedReturnSnapshotToken);
            return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                    .cacheControl(CacheControl.noStore())
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                            .filename("sales-channel-customer-product.csv").build().toString())
                    .body(SalesChannelCustomerProductCsv.render(report));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows a print-friendly rendering of the same selected Sales report result. */
    @StandalonePrintView
    @GetMapping("/reporting/sales-channel-customer-product/print")
    public String printSalesChannelCustomerProduct(@RequestParam(required = false) LocalDate startsOn,
            @RequestParam(required = false) LocalDate endsOn, @RequestParam(defaultValue = "0") int page,
            @RequestParam(required = false) Instant generatedAt,
            @RequestParam(required = false) String cohortSnapshotToken,
            @RequestParam(required = false) String adjustmentSnapshotToken,
            @RequestParam(required = false) String receivedReturnSnapshotToken,
            HttpSession session, Model model) {
        try {
            model.addAttribute("salesReport", querySalesChannelCustomerProduct(session, startsOn, endsOn, page,
                    generatedAt, cohortSnapshotToken, adjustmentSnapshotToken, receivedReturnSnapshotToken));
            return "reporting/sales-channel-customer-product-print";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows contracted subscription run-rate and separately posted billing totals for the selected entity. */
    @GetMapping("/reporting/recurring-revenue")
    public String recurringRevenue(@RequestParam(required = false) LocalDate mrrAsOfDate,
            @RequestParam(required = false) LocalDate billingFromDate,
            @RequestParam(required = false) LocalDate billingThroughDate,
            @RequestParam(required = false) Instant billingAsOf, HttpSession session, Model model) {
        try {
            model.addAttribute("recurringRevenueReport", queryRecurringRevenue(session, mrrAsOfDate,
                    billingFromDate, billingThroughDate, billingAsOf));
            return "reporting/recurring-revenue";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Exports the same recurring-revenue aggregate and source cutoff shown by the report. */
    @GetMapping("/reporting/recurring-revenue.csv")
    public ResponseEntity<String> exportRecurringRevenue(@RequestParam(required = false) LocalDate mrrAsOfDate,
            @RequestParam(required = false) LocalDate billingFromDate,
            @RequestParam(required = false) LocalDate billingThroughDate,
            @RequestParam(required = false) Instant billingAsOf, HttpSession session) {
        try {
            RecurringRevenueReport report = queryRecurringRevenue(session, mrrAsOfDate, billingFromDate,
                    billingThroughDate, billingAsOf);
            return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                    .cacheControl(CacheControl.noStore())
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                            .filename("recurring-revenue.csv").build().toString())
                    .body(RecurringRevenueCsv.render(report));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows a print-friendly rendering of the same recurring-revenue snapshot. */
    @StandalonePrintView
    @GetMapping("/reporting/recurring-revenue/print")
    public String printRecurringRevenue(@RequestParam(required = false) LocalDate mrrAsOfDate,
            @RequestParam(required = false) LocalDate billingFromDate,
            @RequestParam(required = false) LocalDate billingThroughDate,
            @RequestParam(required = false) Instant billingAsOf, HttpSession session, Model model) {
        try {
            model.addAttribute("recurringRevenueReport", queryRecurringRevenue(session, mrrAsOfDate,
                    billingFromDate, billingThroughDate, billingAsOf));
            return "reporting/recurring-revenue-print";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows one bounded page of the accepted-quote conversion cohort. */
    @GetMapping("/reporting/quote-conversion")
    public String quoteConversion(@RequestParam(required = false) LocalDate acceptedFrom,
                                  @RequestParam(required = false) LocalDate acceptedThrough,
                                  @RequestParam(required = false) LocalDateTime asOf,
                                  @RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "25") int size,
                                  HttpSession session, Model model) {
        try {
            requireQuoteConversionAdministrator(actor(session));
            QuoteConversionQuery query = quoteConversionQuery(acceptedFrom, acceptedThrough, asOf);
            QuoteConversionReport report = reporting.quoteConversionReport(actor(session), entityId(session),
                    query.acceptedFrom(), query.acceptedThrough(), query.asOf(), page, size);
            model.addAttribute("quoteConversionReport", report);
            model.addAttribute("asOfUtc", query.asOfUtc());
            return "reporting/quote-conversion";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Downloads the same whole-cohort summary and accepted-quote page shown by the report. */
    @GetMapping("/reporting/quote-conversion.csv")
    public ResponseEntity<String> exportQuoteConversion(@RequestParam(required = false) LocalDate acceptedFrom,
            @RequestParam(required = false) LocalDate acceptedThrough,
            @RequestParam(required = false) LocalDateTime asOf,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "25") int size,
            HttpSession session) {
        try {
            requireQuoteConversionAdministrator(actor(session));
            QuoteConversionQuery query = quoteConversionQuery(acceptedFrom, acceptedThrough, asOf);
            QuoteConversionReport report = reporting.quoteConversionReport(actor(session), entityId(session),
                    query.acceptedFrom(), query.acceptedThrough(), query.asOf(), page, size);
            return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                    .cacheControl(CacheControl.noStore())
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                            .filename("quote-conversion.csv").build().toString())
                    .body(QuoteConversionCsv.render(report));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows the print-friendly version of the same accepted-quote summary and page. */
    @StandalonePrintView
    @GetMapping("/reporting/quote-conversion/print")
    public String printQuoteConversion(@RequestParam(required = false) LocalDate acceptedFrom,
            @RequestParam(required = false) LocalDate acceptedThrough,
            @RequestParam(required = false) LocalDateTime asOf,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "25") int size,
            HttpSession session, Model model) {
        try {
            requireQuoteConversionAdministrator(actor(session));
            QuoteConversionQuery query = quoteConversionQuery(acceptedFrom, acceptedThrough, asOf);
            QuoteConversionReport report = reporting.quoteConversionReport(actor(session), entityId(session),
                    query.acceptedFrom(), query.acceptedThrough(), query.asOf(), page, size);
            model.addAttribute("quoteConversionReport", report);
            model.addAttribute("asOfUtc", query.asOfUtc());
            return "reporting/quote-conversion-print";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows a separately paged list of Sales orders for one accepted quote. */
    @GetMapping("/reporting/quote-conversion/orders")
    public String quoteConversionOrders(@RequestParam long quoteId,
            @RequestParam(required = false) LocalDate acceptedFrom,
            @RequestParam(required = false) LocalDate acceptedThrough,
            @RequestParam(required = false) LocalDateTime asOf,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "25") int size,
            HttpSession session, Model model) {
        try {
            requireQuoteConversionAdministrator(actor(session));
            QuoteConversionQuery query = quoteConversionQuery(acceptedFrom, acceptedThrough, asOf);
            QuoteConversionOrderPage orderPage = reporting.quoteConversionOrders(actor(session), entityId(session),
                    quoteId, query.asOf(), page, size);
            model.addAttribute("quoteConversionOrderPage", orderPage);
            model.addAttribute("acceptedFrom", query.acceptedFrom());
            model.addAttribute("acceptedThrough", query.acceptedThrough());
            model.addAttribute("asOfUtc", query.asOfUtc());
            return "reporting/quote-conversion-orders";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Downloads one page of orders from the independent quote drilldown snapshot. */
    @GetMapping("/reporting/quote-conversion/orders.csv")
    public ResponseEntity<String> exportQuoteConversionOrders(@RequestParam long quoteId,
            @RequestParam(required = false) LocalDate acceptedFrom,
            @RequestParam(required = false) LocalDate acceptedThrough,
            @RequestParam(required = false) LocalDateTime asOf,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "25") int size,
            HttpSession session) {
        try {
            requireQuoteConversionAdministrator(actor(session));
            QuoteConversionQuery query = quoteConversionQuery(acceptedFrom, acceptedThrough, asOf);
            QuoteConversionOrderPage orderPage = reporting.quoteConversionOrders(actor(session), entityId(session),
                    quoteId, query.asOf(), page, size);
            return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                    .cacheControl(CacheControl.noStore())
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                            .filename("quote-conversion-orders.csv").build().toString())
                    .body(QuoteConversionCsv.renderOrders(orderPage));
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

    /** Shows the administrator-only aggregate Quality report or its required date-range form. */
    @GetMapping("/reporting/quality-defects")
    public String qualityDefects(@RequestParam(required = false) LocalDate startsOn,
                                 @RequestParam(required = false) LocalDate endsOn,
                                 HttpSession session, Model model) {
        try {
            if (startsOn == null && endsOn == null) {
                Actor currentActor = actor(session);
                requireQualityDefectAdministrator(currentActor);
                model.addAttribute("qualityDefectEntity", platform.legalEntity(currentActor, entityId(session)));
                return "reporting/quality-defects";
            }
            addQualityDefectModel(queryQualityDefects(session, startsOn, endsOn), model);
            return "reporting/quality-defects";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Downloads the same aggregate-only Quality report shown by the page. */
    @GetMapping("/reporting/quality-defects.csv")
    public ResponseEntity<String> exportQualityDefects(@RequestParam(required = false) LocalDate startsOn,
                                                        @RequestParam(required = false) LocalDate endsOn,
                                                        HttpSession session) {
        try {
            QualityDefectReport report = queryQualityDefects(session, startsOn, endsOn);
            return ResponseEntity.ok()
                    .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                    .cacheControl(CacheControl.noStore())
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                            .filename("quality-defects.csv").build().toString())
                    .body(QualityDefectCsv.render(report));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Renders a printable copy of the same administrator-authorized aggregate Quality report. */
    @StandalonePrintView
    @GetMapping("/reporting/quality-defects/print")
    public String printQualityDefects(@RequestParam(required = false) LocalDate startsOn,
                                      @RequestParam(required = false) LocalDate endsOn,
                                      HttpSession session, Model model) {
        try {
            addQualityDefectModel(queryQualityDefects(session, startsOn, endsOn), model);
            return "reporting/quality-defects-print";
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

    /** Shows the authorized aggregate manufacturing-yield report for the selected entity. */
    @GetMapping("/reporting/manufacturing-yield")
    public String manufacturingYield(@RequestParam(required = false) LocalDate startsOn,
                                     @RequestParam(required = false) LocalDate endsOn,
                                     HttpSession session, Model model) {
        try {
            model.addAttribute("yieldReport", queryManufacturingYield(session, startsOn, endsOn));
            return "reporting/manufacturing-yield";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Downloads the same aggregate-only manufacturing-yield report shown by the page. */
    @GetMapping("/reporting/manufacturing-yield.csv")
    public ResponseEntity<String> exportManufacturingYield(@RequestParam(required = false) LocalDate startsOn,
                                                            @RequestParam(required = false) LocalDate endsOn,
                                                            HttpSession session) {
        try {
            ManufacturingYieldReport report = queryManufacturingYield(session, startsOn, endsOn);
            return ResponseEntity.ok()
                    .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                    .cacheControl(CacheControl.noStore())
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                            .filename("manufacturing-yield.csv").build().toString())
                    .body(ManufacturingYieldCsv.render(report));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Renders a printable copy of the same authorized aggregate manufacturing-yield report. */
    @StandalonePrintView
    @GetMapping("/reporting/manufacturing-yield/print")
    public String printManufacturingYield(@RequestParam(required = false) LocalDate startsOn,
                                          @RequestParam(required = false) LocalDate endsOn,
                                          HttpSession session, Model model) {
        try {
            model.addAttribute("yieldReport", queryManufacturingYield(session, startsOn, endsOn));
            return "reporting/manufacturing-yield-print";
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

    /** Shows the authorized on-hand turns result or its entity-local year-to-date date form. */
    @GetMapping("/reporting/inventory-turns")
    public String inventoryTurns(@RequestParam(required = false) LocalDate startsOn,
                                 @RequestParam(required = false) LocalDate endsOn,
                                 HttpSession session, Model model) {
        try {
            if (startsOn == null && endsOn == null) {
                Actor currentActor = actor(session);
                requireInventoryTurnsAdministrator(currentActor);
                long currentEntityId = entityId(session);
                ZoneId zone = ZoneId.of(platform.entityTimeZone(currentActor, currentEntityId));
                LocalDate localToday = LocalDate.now(reportingClock.withZone(zone));
                model.addAttribute("inventoryTurnsEntity", platform.legalEntity(currentActor, currentEntityId));
                model.addAttribute("inventoryTurnsStartsOn", localToday.withDayOfYear(1));
                model.addAttribute("inventoryTurnsEndsOn", localToday);
                return "reporting/inventory-turns";
            }
            model.addAttribute("inventoryTurnsReport", queryInventoryTurns(session, startsOn, endsOn));
            return "reporting/inventory-turns";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Downloads the same aggregate-only on-hand turns result shown by the page. */
    @GetMapping("/reporting/inventory-turns.csv")
    public ResponseEntity<String> exportInventoryTurns(@RequestParam(required = false) LocalDate startsOn,
                                                        @RequestParam(required = false) LocalDate endsOn,
                                                        HttpSession session) {
        try {
            InventoryTurnsReport report = queryInventoryTurns(session, startsOn, endsOn);
            return ResponseEntity.ok()
                    .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                    .cacheControl(CacheControl.noStore())
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                            .filename("inventory-turns.csv").build().toString())
                    .body(InventoryTurnsCsv.render(report));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Renders the same authorized on-hand turns result as a standalone print view. */
    @StandalonePrintView
    @GetMapping("/reporting/inventory-turns/print")
    public String printInventoryTurns(@RequestParam(required = false) LocalDate startsOn,
                                      @RequestParam(required = false) LocalDate endsOn,
                                      HttpSession session, Model model) {
        try {
            model.addAttribute("inventoryTurnsReport", queryInventoryTurns(session, startsOn, endsOn));
            return "reporting/inventory-turns-print";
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

    /** Shows DSO, DIO, and DPO with their source balances and inclusive period flows. */
    @GetMapping("/reporting/cash-conversion-cycle")
    public String cashConversionCycle(@RequestParam(required = false) LocalDate startsOn,
            @RequestParam(required = false) LocalDate endsOn, HttpSession session, Model model) {
        try {
            model.addAttribute("cashConversionReport", queryCashConversionCycle(session, startsOn, endsOn));
            return "reporting/cash-conversion-cycle";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Exports the same cash-conversion inputs and results shown by the report. */
    @GetMapping("/reporting/cash-conversion-cycle.csv")
    public ResponseEntity<String> exportCashConversionCycle(@RequestParam(required = false) LocalDate startsOn,
            @RequestParam(required = false) LocalDate endsOn, HttpSession session) {
        try {
            CashConversionCycleReport report = queryCashConversionCycle(session, startsOn, endsOn);
            return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                    .cacheControl(CacheControl.noStore())
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                            .filename("cash-conversion-cycle.csv").build().toString())
                    .body(CashConversionCycleCsv.render(report));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows a print-friendly rendering of the same cash-conversion snapshot. */
    @StandalonePrintView
    @GetMapping("/reporting/cash-conversion-cycle/print")
    public String printCashConversionCycle(@RequestParam(required = false) LocalDate startsOn,
            @RequestParam(required = false) LocalDate endsOn, HttpSession session, Model model) {
        try {
            model.addAttribute("cashConversionReport", queryCashConversionCycle(session, startsOn, endsOn));
            return "reporting/cash-conversion-cycle-print";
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

    /** Resolves the selected entity's local year-to-date defaults and delegates the same query for every format.
     * @param session administrator session with selected entity
     * @param startsOn optional inclusive start date
     * @param endsOn optional inclusive end date
     * @return the authorized report result
     */
    private CashConversionCycleReport queryCashConversionCycle(HttpSession session,
            LocalDate startsOn, LocalDate endsOn) {
        Actor actor = actor(session);
        requireCashConversionAdministrator(actor);
        long entityId = entityId(session);
        ZoneId zone = ZoneId.of(platform.entityTimeZone(actor, entityId));
        LocalDate localToday = LocalDate.now(reportingClock.withZone(zone));
        LocalDate reportEndsOn = endsOn == null ? localToday : endsOn;
        LocalDate reportStartsOn = startsOn == null ? reportEndsOn.withDayOfYear(1) : startsOn;
        return reporting.cashConversionCycle(actor, entityId, reportStartsOn, reportEndsOn);
    }

    private RecurringRevenueReport queryRecurringRevenue(HttpSession session, LocalDate mrrAsOfDate,
            LocalDate billingFromDate, LocalDate billingThroughDate, Instant billingAsOf) {
        Actor actor = actor(session);
        requireRecurringRevenueAdministrator(actor);
        long entityId = entityId(session);
        ZoneId zone = ZoneId.of(platform.entityTimeZone(actor, entityId));
        LocalDate localToday = LocalDate.now(reportingClock.withZone(zone));
        LocalDate reportMrrAsOfDate = mrrAsOfDate == null ? localToday : mrrAsOfDate;
        LocalDate reportBillingFromDate = billingFromDate == null
                ? reportMrrAsOfDate.withDayOfYear(1) : billingFromDate;
        LocalDate reportBillingThroughDate = billingThroughDate == null
                ? reportMrrAsOfDate : billingThroughDate;
        Instant reportBillingAsOf = billingAsOf == null
                ? reportingClock.instant().truncatedTo(ChronoUnit.SECONDS) : billingAsOf;
        RecurringRevenueReportRequest request = new RecurringRevenueReportRequest(reportMrrAsOfDate,
                reportBillingFromDate, reportBillingThroughDate, reportBillingAsOf);
        return reporting.recurringRevenueReport(actor, entityId, request);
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

    private QualityDefectReport queryQualityDefects(HttpSession session, LocalDate startsOn, LocalDate endsOn) {
        return reporting.qualityDefects(actor(session), entityId(session), startsOn, endsOn);
    }

    private InventoryTurnsReport queryInventoryTurns(HttpSession session, LocalDate startsOn, LocalDate endsOn) {
        return reporting.inventoryTurns(actor(session), entityId(session), startsOn, endsOn);
    }

    private static void addQualityDefectModel(QualityDefectReport report, Model model) {
        model.addAttribute("qualityDefectReport", report);
        model.addAttribute("noInspectedUnits", report.statuses().contains(QualityDefectReportStatus.NO_INSPECTED_UNITS));
        model.addAttribute("noTerminalSampleDecisions",
                report.statuses().contains(QualityDefectReportStatus.NO_TERMINAL_SAMPLE_DECISIONS));
        model.addAttribute("noQualityActivity", report.statuses().contains(QualityDefectReportStatus.NO_QUALITY_ACTIVITY));
    }

    private static void requireQualityDefectAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may view quality defect reports.");
        }
    }

    private ManufacturingYieldReport queryManufacturingYield(HttpSession session, LocalDate startsOn,
                                                               LocalDate endsOn) {
        return reporting.manufacturingYield(actor(session), entityId(session), startsOn, endsOn);
    }

    private QuoteConversionQuery quoteConversionQuery(LocalDate acceptedFrom, LocalDate acceptedThrough,
            LocalDateTime asOfUtc) {
        LocalDate utcToday = LocalDate.now(reportingClock.withZone(ZoneOffset.UTC));
        LocalDate through = acceptedThrough == null ? utcToday : acceptedThrough;
        LocalDate from = acceptedFrom == null ? through.withDayOfYear(1) : acceptedFrom;
        if (from.isAfter(through)) {
            throw new IllegalArgumentException("Accepted quote date range must be ordered.");
        }
        Instant asOf = asOfUtc == null
                ? reportingClock.instant().truncatedTo(ChronoUnit.SECONDS) : asOfUtc.toInstant(ZoneOffset.UTC);
        LocalDateTime formValue = asOfUtc == null ? LocalDateTime.ofInstant(asOf, ZoneOffset.UTC) : asOfUtc;
        return new QuoteConversionQuery(from, through, asOf, formValue);
    }

    private static void requireQuoteConversionAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may view quote conversion reports.");
        }
    }

    private static void requireSalesReportAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may view Sales reports.");
        }
    }

    private static void requireRecurringRevenueAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may view recurring-revenue reports.");
        }
    }

    private static void requireCashConversionAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may view cash-conversion reports.");
        }
    }

    private static void requireInventoryTurnsAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may view on-hand inventory turns.");
        }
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

    private SalesChannelCustomerProductReport querySalesChannelCustomerProduct(HttpSession session,
            LocalDate startsOn, LocalDate endsOn, int page, Instant generatedAt, String cohortSnapshotToken,
            String adjustmentSnapshotToken, String receivedReturnSnapshotToken) {
        Actor actor = actor(session);
        requireSalesReportAdministrator(actor);
        long entityId = entityId(session);
        ZoneId zone = ZoneId.of(platform.entityTimeZone(actor, entityId));
        LocalDate reportEndsOn = endsOn == null ? LocalDate.now(reportingClock.withZone(zone)) : endsOn;
        LocalDate reportStartsOn = startsOn == null ? reportEndsOn.withDayOfYear(1) : startsOn;
        SalesChannelCustomerProductReportRequest request = new SalesChannelCustomerProductReportRequest(
                reportStartsOn, reportEndsOn, page, SALES_REPORT_PAGE_SIZE, generatedAt,
                nullableToken(cohortSnapshotToken), nullableToken(adjustmentSnapshotToken),
                nullableToken(receivedReturnSnapshotToken));
        return reporting.salesChannelCustomerProductReport(actor, entityId, request);
    }

    private static String nullableToken(String token) {
        return token == null || token.isBlank() ? null : token;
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