// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.FinancialStatement;
import org.kitchensink.erp.accounting.api.Granularity;
import org.kitchensink.erp.accounting.api.PeriodAmount;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.LocalPersona;
import org.kitchensink.erp.platform.api.Notification;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.receivables.api.AgingBucketCode;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.kitchensink.erp.sales.api.SalesOrderDayCount;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.service.api.ServiceTicketState;
import org.kitchensink.erp.service.api.ServiceTicketStateCount;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;

/** Serves the platform-owned dashboard and UI component examples. */
@Controller
public class UiController {
    private static final DateTimeFormatter AS_OF_FORMAT =
            DateTimeFormatter.ofPattern("MMM d, yyyy 'at' HH:mm z", Locale.ENGLISH);
    private static final DateTimeFormatter TREND_DAY_FORMAT =
            DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter TREND_MONTH_FORMAT =
            DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter TREND_WEEK_FORMAT =
            DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);
    private static final List<SalesOrderStatus> OPEN_ORDER_STATUSES = List.of(
            SalesOrderStatus.ON_HOLD,
            SalesOrderStatus.OPEN,
            SalesOrderStatus.PARTIALLY_RESERVED,
            SalesOrderStatus.READY_TO_FULFILL,
            SalesOrderStatus.PARTIALLY_FULFILLED);
    private static final Set<ServiceTicketState> OPEN_SERVICE_TICKET_STATES = Set.of(
            ServiceTicketState.OPEN,
            ServiceTicketState.IN_PROGRESS,
            ServiceTicketState.WAITING_FOR_PARTS);

    private final PlatformService platform;
    private final AccountingService accounting;
    private final SalesService sales;
    private final ServiceTicketService serviceTickets;
    private final InventoryService inventory;
    private final ReceivablesService receivables;
    private final ReportingService reporting;
    private final String correspondingSourceUrl;

    /**
     * Creates the UI controller.
     * @param platform public platform services for the active local persona and entity
     * @param accounting public entity-scoped ledger queries
     * @param sales public entity-scoped sales-order queries
     * @param serviceTickets public entity-scoped service ticket counts
     * @param inventory public entity-scoped inventory valuation query
     * @param receivables public entity-scoped aging query
     * @param reporting public entity-scoped financial reporting query
     * @param correspondingSourceUrl URL to the source corresponding to this deployment, or blank
     */
    public UiController(PlatformService platform, AccountingService accounting, SalesService sales,
            ServiceTicketService serviceTickets, InventoryService inventory, ReceivablesService receivables,
            ReportingService reporting, @Value("${erp.license.corresponding-source-url:}") String correspondingSourceUrl) {
        this.platform = platform;
        this.accounting = accounting;
        this.sales = sales;
        this.serviceTickets = serviceTickets;
        this.inventory = inventory;
        this.receivables = receivables;
        this.reporting = reporting;
        if (!correspondingSourceUrl.isBlank()) {
            URI source = URI.create(correspondingSourceUrl);
            if (!("http".equalsIgnoreCase(source.getScheme()) || "https".equalsIgnoreCase(source.getScheme()))
                    || source.getHost() == null || source.getUserInfo() != null) {
                throw new IllegalArgumentException("Corresponding source URL must be an absolute HTTP(S) URL without credentials");
            }
        }
        this.correspondingSourceUrl = correspondingSourceUrl;
    }

    /**
     * Displays the selected entity's available business metrics, ledger statements and local notifications.
     * @param startsOn inclusive P&amp;L posting-date start, defaulting to January 1 of {@code asOf}'s year
     * @param endsOn inclusive P&amp;L posting-date end, defaulting to {@code asOf}
     * @param asOf inclusive balance-sheet posting-date cutoff, defaulting to the entity's local date
     * @param salesTrendPeriod selected period for aligned Sales and Accounting buckets
     * @param session the local persona and entity selection
     * @param model server-rendered page model
     * @return the dashboard view
     */
    @GetMapping("/dashboard")
    public String dashboard(@RequestParam(required = false) LocalDate startsOn,
                            @RequestParam(required = false) LocalDate endsOn,
                            @RequestParam(required = false) LocalDate asOf,
                            @RequestParam(required = false, defaultValue = "30d") String salesTrendPeriod,
                            HttpSession session, Model model) {
        ShellContext context = shellContext(session);
        addShellModel(context, model);
        model.addAttribute("timeZone", context.timeZone());
        model.addAttribute("viewedAt", AS_OF_FORMAT.format(ZonedDateTime.now(context.timeZone())));
        model.addAttribute("recentNotifications", context.notifications().stream().limit(5).toList());
        LocalDate reportAsOf = asOf == null ? LocalDate.now(context.timeZone()) : asOf;
        LocalDate reportStartsOn = startsOn == null ? reportAsOf.withDayOfYear(1) : startsOn;
        LocalDate reportEndsOn = endsOn == null ? reportAsOf : endsOn;
        if (reportStartsOn.isAfter(reportEndsOn) || reportEndsOn.isAfter(reportAsOf)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Financial dashboard dates must satisfy startsOn <= endsOn <= asOf.");
        }
        var financialDashboard = reporting.financialDashboard(context.actor(), context.selectedEntity().id(),
                reportStartsOn, reportEndsOn, reportAsOf);
        boolean balanceCheckBalanced = financialDashboard.balanceSheet().total().compareTo(BigDecimal.ZERO) == 0;
        model.addAttribute("financialDashboard", financialDashboard);
        model.addAttribute("reportStartsOn", reportStartsOn);
        model.addAttribute("reportEndsOn", reportEndsOn);
        model.addAttribute("reportAsOf", reportAsOf);
        model.addAttribute("profitAndLossAmount", financialDashboard.profitAndLoss().currency() + " "
                + financialDashboard.profitAndLoss().total().toPlainString());
        model.addAttribute("balanceCheckStatus", balanceCheckBalanced ? "Balanced" : "Out of balance");
        model.addAttribute("balanceCheckAmount", financialDashboard.balanceSheet().currency() + " "
                + financialDashboard.balanceSheet().total().toPlainString());
        model.addAttribute("balanceCheckTone", balanceCheckBalanced ? "teal" : "red");
        SalesTrendPeriod selectedTrendPeriod = SalesTrendPeriod.from(salesTrendPeriod);
        DashboardMetrics dashboardMetrics = dashboardMetrics(context, reportAsOf, selectedTrendPeriod);
        model.addAttribute("dashboardKpis", dashboardMetrics.kpis());
        model.addAttribute("notReportedMetrics", dashboardMetrics.notReported());
        model.addAttribute("notAuthorizedMetrics", dashboardMetrics.notAuthorized());
        model.addAttribute("receivablesAging", dashboardMetrics.receivablesAging());
        model.addAttribute("salesTrend", dashboardMetrics.salesTrend());
        model.addAttribute("selectedSalesTrendPeriod", selectedTrendPeriod.code());
        model.addAttribute("inventoryCategories", dashboardMetrics.inventoryCategories());
        return "app/dashboard";
    }

    private DashboardMetrics dashboardMetrics(ShellContext context, LocalDate asOf, SalesTrendPeriod trendPeriod) {
        List<DashboardKpi> kpis = new ArrayList<>();
        List<String> notReported = new ArrayList<>();
        List<String> notAuthorized = new ArrayList<>();
        addRevenueYtd(context, asOf, kpis, notReported, notAuthorized);
        addOpenOrders(context, kpis, notAuthorized);
        addServiceTickets(context, kpis, notAuthorized);
        addInventoryValue(context, kpis, notAuthorized);
        ChartPresentation.CategoryBars inventoryCategories = addInventoryCategories(context, notAuthorized);
        ChartPresentation.AgingDonut agingChart = addAgingReceivables(context, asOf, kpis, notAuthorized);
        ChartPresentation.TrendChart salesTrend = addSalesTrend(context, asOf, trendPeriod, notAuthorized);
        notReported.addAll(List.of("Purchase Pipeline", "Risk Alerts"));
        return new DashboardMetrics(List.copyOf(kpis), String.join(", ", notReported),
                String.join(", ", notAuthorized), agingChart, salesTrend, inventoryCategories);
    }

    private void addRevenueYtd(ShellContext context, LocalDate asOf, List<DashboardKpi> kpis,
                               List<String> notReported, List<String> notAuthorized) {
        Actor actor = context.actor();
        long entityId = context.selectedEntity().id();
        try {
            var fiscalYear = platform.fiscalYearOn(actor, entityId, asOf);
            if (fiscalYear.isEmpty()) {
                notReported.add("Revenue YTD");
                return;
            }
            Set<Long> revenueAccounts = accounting.accounts(actor, entityId, false).stream()
                    .filter(account -> account.type() == AccountType.REVENUE)
                    .map(AccountingAccount::id)
                    .collect(Collectors.toSet());
            FinancialStatement current = accounting.profitAndLoss(actor, entityId,
                    fiscalYear.get().startsOn(), asOf);
            BigDecimal currentRevenue = revenueAmount(current, revenueAccounts);
            LocalDate previousAsOf = asOf.minusYears(1);
            BigDecimal previousRevenue = platform.fiscalPeriodOn(actor, entityId, previousAsOf).isPresent()
                    ? revenueAmount(accounting.profitAndLoss(actor, entityId,
                            fiscalYear.get().startsOn().minusYears(1), previousAsOf), revenueAccounts)
                    : null;
            BigDecimal change = previousRevenue == null ? null : currentRevenue.subtract(previousRevenue);
            String comparator = previousRevenue == null ? "No comparison available"
                    : "vs prior year (" + currencyAmount(current.currency(), previousRevenue) + ")";
            String trend = change == null ? null : signedCurrencyAmount(current.currency(), change);
            String trendDirection = change == null ? null
                    : change.signum() > 0 ? "up" : change.signum() < 0 ? "down" : "flat";
            String href = "/reporting/financial-dashboard?startsOn=" + fiscalYear.get().startsOn()
                    + "&endsOn=" + asOf + "&asOf=" + asOf;
            kpis.add(new DashboardKpi("Revenue YTD", "reports",
                    currentRevenue.signum() < 0 ? "red" : "green",
                    currencyAmount(current.currency(), currentRevenue), trend, trendDirection,
                    comparator, href, null));
        } catch (SecurityException ex) {
            notAuthorized.add("Revenue YTD");
        }
    }


    private void addOpenOrders(ShellContext context, List<DashboardKpi> kpis, List<String> notAuthorized) {
        try {
            long total = OPEN_ORDER_STATUSES.stream()
                    .mapToLong(status -> sales.searchOrders(context.actor(), context.selectedEntity().id(),
                            "", status, 0, 1).total())
                    .sum();
            kpis.add(new DashboardKpi("Open Orders", "orders", "blue", Long.toString(total), null, null,
                    "Includes orders on credit hold · No comparison available", "/sales", null));
        } catch (SecurityException ex) {
            notAuthorized.add("Open Orders");
        }
    }

    private void addServiceTickets(ShellContext context, List<DashboardKpi> kpis, List<String> notAuthorized) {
        try {
            long total = serviceTickets.ticketCountsByState(context.actor(), context.selectedEntity().id()).stream()
                    .filter(stateCount -> OPEN_SERVICE_TICKET_STATES.contains(stateCount.state()))
                    .mapToLong(ServiceTicketStateCount::count)
                    .sum();
            kpis.add(new DashboardKpi("Service Tickets", "service", "teal", Long.toString(total), null, null,
                    null, "/service/tickets", null));
        } catch (SecurityException ex) {
            notAuthorized.add("Service Tickets");
        }
    }

    private void addInventoryValue(ShellContext context, List<DashboardKpi> kpis, List<String> notAuthorized) {
        try {
            BigDecimal value = inventory.valuation(context.actor(), context.selectedEntity().id(), null).totalValue();
            String currency = context.selectedEntity().currency();
            kpis.add(new DashboardKpi("Inventory Value", "inventory", "amber", currencyAmount(currency, value),
                    null, null, "Current FIFO carrying cost · No comparison available",
                    "/inventory/valuation", null));
        } catch (SecurityException ex) {
            notAuthorized.add("Inventory Value");
        }
    }

    private ChartPresentation.CategoryBars addInventoryCategories(ShellContext context, List<String> notAuthorized) {
        try {
            return ChartPresentation.inventoryCategories("dashboard-inventory-categories", "Inventory by category",
                    context.selectedEntity().currency(), inventory.valuationByCategory(
                            context.actor(), context.selectedEntity().id(), null));
        } catch (SecurityException ex) {
            notAuthorized.add("Inventory by category");
            return null;
        }
    }

    private ChartPresentation.AgingDonut addAgingReceivables(ShellContext context, LocalDate asOf,
            List<DashboardKpi> kpis, List<String> notAuthorized) {
        try {
            var buckets = receivables.aging(context.actor(), context.selectedEntity().id(), asOf);
            BigDecimal total = buckets.stream().map(bucket -> bucket.amount())
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal overdue = buckets.stream().filter(bucket -> bucket.code() != AgingBucketCode.CURRENT)
                    .map(bucket -> bucket.amount()).reduce(BigDecimal.ZERO, BigDecimal::add);
            String currency = context.selectedEntity().currency();
            List<ChartPresentation.AgingBucket> chartBuckets = buckets.stream()
                    .map(bucket -> new ChartPresentation.AgingBucket(agingLabel(bucket.code()), bucket.amount(),
                            agingTone(bucket.code())))
                    .toList();
            ChartPresentation.AgingDonut chart = ChartPresentation.aging("dashboard-receivables-aging",
                    "Receivables aging", currency, chartBuckets);
            String href = "/receivables/aging?asOf=" + asOf;
            kpis.add(new DashboardKpi("Aging Receivables", "receivables",
                    overdue.signum() > 0 ? "red" : "teal",
                    currencyAmount(currency, total), null, null,
                    "Current open balances · overdue " + currencyAmount(currency, overdue)
                            + " · No comparison available", href, null));
            return chart;
        } catch (SecurityException ex) {
            notAuthorized.add("Aging Receivables");
            return null;
        }
    }

    private ChartPresentation.TrendChart addSalesTrend(ShellContext context, LocalDate asOf,
            SalesTrendPeriod trendPeriod, List<String> notAuthorized) {
        try {
            LocalDate from = trendPeriod.from(asOf);
            long entityId = context.selectedEntity().id();
            List<PeriodAmount> revenuePeriods = accounting.revenueByPeriod(context.actor(), entityId, from, asOf,
                    trendPeriod.granularity());
            List<SalesOrderDayCount> dailyOrders = sales.orderCountByDay(context.actor(), entityId, from, asOf);
            List<TrendBucket> buckets = salesTrendBuckets(revenuePeriods, dailyOrders, trendPeriod, from);
            List<String> periods = buckets.stream().map(TrendBucket::label).toList();
            List<BigDecimal> revenueValues = buckets.stream().map(TrendBucket::revenue).toList();
            List<BigDecimal> orderValues = buckets.stream().map(TrendBucket::orders).toList();
            String description = "Revenue and eligible order count by " + trendPeriod.description() + " in "
                    + context.selectedEntity().currency() + ".";
            return ChartPresentation.trend("dashboard-sales-trend", "Revenue and order count", description, periods,
                    List.of(new ChartPresentation.TrendSeriesInput("Revenue", context.selectedEntity().currency(),
                                    "blue", revenueValues),
                            new ChartPresentation.TrendSeriesInput("Orders", "orders", "teal", orderValues)));
        } catch (SecurityException ex) {
            notAuthorized.add("Sales Trend");
            return null;
        }
    }

    private static List<TrendBucket> salesTrendBuckets(List<PeriodAmount> revenuePeriods,
            List<SalesOrderDayCount> dailyOrders, SalesTrendPeriod trendPeriod, LocalDate from) {
        if (trendPeriod == SalesTrendPeriod.QUARTER) {
            List<TrendBucket> buckets = new ArrayList<>(13);
            for (int index = 0; index < 13; index++) {
                LocalDate bucketFrom = from.plusDays(index * 7L);
                LocalDate bucketTo = bucketFrom.plusDays(6);
                BigDecimal revenue = revenuePeriods.stream()
                        .filter(period -> !period.from().isBefore(bucketFrom) && !period.from().isAfter(bucketTo))
                        .map(PeriodAmount::amount)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                buckets.add(new TrendBucket(trendPeriod.label(bucketFrom, bucketTo), revenue,
                        orderCountBetween(dailyOrders, bucketFrom, bucketTo)));
            }
            return List.copyOf(buckets);
        }
        return revenuePeriods.stream()
                .map(period -> new TrendBucket(trendPeriod.label(period), period.amount(),
                        orderCountBetween(dailyOrders, period.from(), period.to())))
                .toList();
    }

    private static BigDecimal orderCountBetween(List<SalesOrderDayCount> dailyOrders, LocalDate from, LocalDate to) {
        return dailyOrders.stream()
                .filter(order -> !order.day().isBefore(from) && !order.day().isAfter(to))
                .map(order -> BigDecimal.valueOf(order.orderCount()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }


    private static String agingLabel(AgingBucketCode code) {
        return switch (code) {
            case CURRENT -> "Current";
            case DAYS_1_30 -> "1–30 days overdue";
            case DAYS_31_60 -> "31–60 days overdue";
            case DAYS_61_90 -> "61–90 days overdue";
            case DAYS_90_PLUS -> "Over 90 days overdue";
        };
    }

    private static String agingTone(AgingBucketCode code) {
        return switch (code) {
            case CURRENT -> "blue";
            case DAYS_1_30 -> "teal";
            case DAYS_31_60 -> "green";
            case DAYS_61_90 -> "amber";
            case DAYS_90_PLUS -> "red";
        };
    }

    private static String currencyAmount(String currency, BigDecimal amount) {
        return currency + " " + amount.toPlainString();
    }

    private static BigDecimal revenueAmount(FinancialStatement statement, Set<Long> revenueAccounts) {
        return statement.rows().stream().filter(row -> revenueAccounts.contains(row.accountId()))
                .map(row -> row.amount()).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static String signedCurrencyAmount(String currency, BigDecimal amount) {
        return amount.signum() > 0 ? "+" + currencyAmount(currency, amount)
                : currencyAmount(currency, amount);
    }


    /**
     * Displays explicitly fictional examples of the reusable UI components.
     * @param session the local persona and entity selection
     * @param model server-rendered page model
     * @return the component gallery view
     */
    @GetMapping("/ui-gallery")
    public String gallery(HttpSession session, Model model) {
        addShellModel(shellContext(session), model);
        model.addAttribute("galleryFieldErrors", List.of("Example validation message"));
        model.addAttribute("galleryCharts", ChartPresentation.galleryExamples());
        return "app/ui-gallery";
    }

    /**
     * Displays local product and provenance information.
     * @param session the local persona and entity selection
     * @param model server-rendered page model
     * @return the about view
     */
    @GetMapping("/about")
    public String about(HttpSession session, Model model) {
        addShellModel(shellContext(session), model);
        model.addAttribute("correspondingSourceUrl", correspondingSourceUrl);
        return "app/about";
    }

    /**
     * Serves the complete license included in the application artifact.
     * @return the AGPL license text
     */
    @GetMapping("/license")
    @ResponseBody
    public ResponseEntity<Resource> license() {
        return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN)
                .body(new ClassPathResource("META-INF/kitchensink/LICENSE"));
    }

    private void addShellModel(ShellContext context, Model model) {
        model.addAttribute("actor", context.actor());
        model.addAttribute("currentPersona", context.currentPersona());
        model.addAttribute("selectedEntity", context.selectedEntity());
        model.addAttribute("entities", context.entities());
        model.addAttribute("personaChoices", context.personaChoices());
        model.addAttribute("unreadCount", context.unreadCount());
        model.addAttribute("shellError", context.error());
        model.addAttribute("organization", context.organization());
    }

    private ShellContext shellContext(HttpSession session) {
        String selectionError = null;
        Object selectedPersona = session.getAttribute("persona");
        Actor actor;
        try {
            actor = platform.localActor(selectedPersona instanceof String id ? id : "viewer");
        } catch (IllegalArgumentException ex) {
            session.setAttribute("persona", "viewer");
            actor = platform.localActor("viewer");
            selectionError = "The previously selected persona is no longer available; Viewer is selected.";
        }

        Object selectedEntityValue = session.getAttribute("entityId");
        long entityId = selectedEntityValue instanceof Number number ? number.longValue() : 1L;
        LegalEntity selectedEntity;
        try {
            selectedEntity = platform.legalEntity(actor, entityId);
        } catch (SecurityException ex) {
            entityId = 1L;
            session.setAttribute("entityId", entityId);
            selectedEntity = platform.legalEntity(actor, entityId);
            selectionError = "The previously selected entity is no longer available; the default entity is selected.";
        }

        var entityPage = platform.searchLegalEntities(actor, "", 0, 10);
        List<LegalEntity> entities = new ArrayList<>(entityPage.entries());
        boolean selectedEntityIncluded = false;
        for (LegalEntity entity : entities) {
            if (entity.id() == selectedEntity.id()) {
                selectedEntityIncluded = true;
                break;
            }
        }
        if (!selectedEntityIncluded) {
            entities.add(selectedEntity);
        }
        var personaPage = platform.searchSelectablePersonas("", 0, 10);
        List<LocalPersona> personaChoices = new ArrayList<>(personaPage.entries());
        String actorId = actor.id();
        if (personaChoices.stream().noneMatch(persona -> persona.id().equals(actorId))) {
            personaChoices.add(platform.selectablePersona(actorId));
        }
        LocalPersona currentPersona = platform.selectablePersona(actorId);

        ZoneId timeZone = ZoneId.of(platform.entityTimeZone(actor, entityId));
        List<Notification> notifications = platform.inbox(actor, entityId);
        long unreadCount = notifications.stream().filter(notification -> notification.readAt() == null).count();
        return new ShellContext(actor, currentPersona, selectedEntity, List.copyOf(entities),
                List.copyOf(personaChoices), timeZone, notifications, unreadCount,
                platform.organizationName(), selectionError);
    }

    private record ShellContext(Actor actor, LocalPersona currentPersona, LegalEntity selectedEntity, List<LegalEntity> entities,
                                List<LocalPersona> personaChoices, ZoneId timeZone,
                                List<Notification> notifications, long unreadCount,
                                String organization, String error) {
    }

    /** One source-backed KPI formatted for the dashboard's shared card fragment. */
    public record DashboardKpi(String title, String icon, String tone, String value, String trend,
                               String trendDirection, String comparator, String href, String unavailableReason) {
    }

    private record DashboardMetrics(List<DashboardKpi> kpis, String notReported, String notAuthorized,
                                    ChartPresentation.AgingDonut receivablesAging,
                                    ChartPresentation.TrendChart salesTrend,      
                                    ChartPresentation.CategoryBars inventoryCategories) {
    }

    private record TrendBucket(String label, BigDecimal revenue, BigDecimal orders) {
    }

    private enum SalesTrendPeriod {
        THIRTY_DAYS("30d", Granularity.DAY),
        QUARTER("quarter", Granularity.DAY),
        LAST_TWELVE_MONTHS("12m", Granularity.MONTH);

        private final String code;
        private final Granularity granularity;

        SalesTrendPeriod(String code, Granularity granularity) {
            this.code = code;
            this.granularity = granularity;
        }

        private static SalesTrendPeriod from(String value) {
            return switch (value) {
                case "quarter" -> QUARTER;
                case "12m" -> LAST_TWELVE_MONTHS;
                default -> THIRTY_DAYS;
            };
        }

        private LocalDate from(LocalDate asOf) {
            return switch (this) {
                case THIRTY_DAYS -> asOf.minusDays(29);
                case QUARTER -> asOf.minusDays(90);
                case LAST_TWELVE_MONTHS -> asOf.withDayOfMonth(1).minusMonths(11);
            };
        }

        private String code() {
            return code;
        }

        private Granularity granularity() {
            return granularity;
        }

        private String description() {
            return switch (this) {
                case THIRTY_DAYS -> "daily buckets for the last 30 days";
                case QUARTER -> "weekly buckets for the last 13 weeks";
                case LAST_TWELVE_MONTHS -> "monthly buckets for the last 12 calendar months";
            };
        }

        private String label(PeriodAmount period) {
            return label(period.from(), period.to());
        }

        private String label(LocalDate from, LocalDate to) {
            return switch (this) {
                case THIRTY_DAYS -> TREND_DAY_FORMAT.format(from);
                case QUARTER -> from.getYear() == to.getYear()
                        ? TREND_WEEK_FORMAT.format(from) + "–" + TREND_WEEK_FORMAT.format(to) + ", " + to.getYear()
                        : TREND_DAY_FORMAT.format(from) + "–" + TREND_DAY_FORMAT.format(to);
                case LAST_TWELVE_MONTHS -> TREND_MONTH_FORMAT.format(from);
            };
        }
    }
}
