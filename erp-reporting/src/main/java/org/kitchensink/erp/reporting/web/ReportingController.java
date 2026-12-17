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
import org.kitchensink.erp.reporting.api.FinancialDashboard;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.kitchensink.erp.reporting.internal.FinancialDashboardCsv;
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

/** Serves entity-authorized views and exports of the public financial dashboard query. */
@Controller
public class ReportingController {
    private final ReportingService reporting;
    private final PlatformService platform;

    /** Creates the reporting routes. */
    public ReportingController(ReportingService reporting, PlatformService platform) {
        this.reporting = reporting;
        this.platform = platform;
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

    private FinancialDashboard query(HttpSession session, LocalDate startsOn, LocalDate endsOn, LocalDate asOf) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        LocalDate reportAsOf = asOf == null
                ? LocalDate.now(ZoneId.of(platform.entityTimeZone(actor, entityId))) : asOf;
        LocalDate reportStartsOn = startsOn == null ? reportAsOf.withDayOfYear(1) : startsOn;
        LocalDate reportEndsOn = endsOn == null ? reportAsOf : endsOn;
        return reporting.financialDashboard(actor, entityId, reportStartsOn, reportEndsOn, reportAsOf);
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