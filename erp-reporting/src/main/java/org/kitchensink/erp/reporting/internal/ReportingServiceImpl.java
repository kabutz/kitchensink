// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.projects.api.Project;
import org.kitchensink.erp.projects.api.ProjectStatus;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.reporting.api.ProjectMarginReport;
import org.kitchensink.erp.reporting.api.ProjectMarginRow;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.reporting.api.FinancialDashboard;
import org.kitchensink.erp.reporting.api.InventoryAgingReport;
import org.kitchensink.erp.reporting.api.OverdueBalancesReport;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.kitchensink.erp.reporting.api.ServiceSlaExposureReport;
import org.kitchensink.erp.reporting.api.ServiceSlaExposureStatus;
import org.kitchensink.erp.reporting.api.WorkforceUtilizationDetailPage;
import org.kitchensink.erp.reporting.api.WorkforceUtilizationDetailRow;
import org.kitchensink.erp.reporting.api.WorkforceUtilizationReport;
import org.kitchensink.erp.reporting.api.WorkforceUtilizationStatus;
import org.kitchensink.erp.reporting.api.QuoteConversionOrderPage;
import org.kitchensink.erp.reporting.api.QuoteConversionOrderRow;
import org.kitchensink.erp.reporting.api.QuoteConversionRateStatus;
import org.kitchensink.erp.reporting.api.QuoteConversionReport;
import org.kitchensink.erp.reporting.api.QuoteConversionRow;
import org.kitchensink.erp.quotations.api.AcceptedQuotation;
import org.kitchensink.erp.quotations.api.QuotationHistory;
import org.kitchensink.erp.quotations.api.QuotationPage;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.quotations.api.QuotationStatus;
import org.kitchensink.erp.sales.api.SalesOrder;
import org.kitchensink.erp.sales.api.SalesPage;
import org.kitchensink.erp.sales.api.SalesQuoteConversionSummary;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.api.ServiceSlaBacklogSnapshot;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.workforce.api.WorkforceUtilizationEmployee;
import org.kitchensink.erp.workforce.api.WorkforceUtilizationEmployeePage;
import org.kitchensink.erp.workforce.api.WorkforceUtilizationTotals;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Delegates authorized reports to their owning modules within one read snapshot. */
public class ReportingServiceImpl implements ReportingService {
    private static final String OVERDUE_LIMITATION_NOTE = "Amounts are producer-reported open balances with no "
            + "currency conversion. Legacy foreign-currency invoices may exist; AR and AP are shown separately "
            + "and are not netted.";
    private static final String WORKFORCE_LIMITATION_NOTE = "Scheduled hours use local wall-clock time in the entity's "
            + "current time zone. Approved work is grouped by work date; this current-state period proxy is not "
            + "shift attendance or payroll, and later reversals or cancellations can change a rerun.";
    private static final int MAX_DETAIL_PAGE = 1000;
    private static final int MAX_DETAIL_SIZE = 100;
    private static final int QUOTE_SOURCE_PAGE_SIZE = 100;
    private static final long MAX_QUOTE_COHORT_SIZE = (long) (MAX_DETAIL_PAGE + 1) * QUOTE_SOURCE_PAGE_SIZE;
    private static final Duration QUOTE_OBSERVATION_WINDOW = Duration.ofDays(30);
    private static final int DISPLAY_HOUR_SCALE = 4;
    private static final int DISPLAY_PERCENT_SCALE = 2;

    private record UtilizationValues(long availableSeconds, long overPlanSeconds, BigDecimal scheduledHours,
                                     BigDecimal approvedLeaveHours, BigDecimal availableHours,
                                     BigDecimal approvedWorkedHours, BigDecimal utilizationPercent,
                                     BigDecimal overPlanHours, WorkforceUtilizationStatus status) {}

    private final PlatformService platform;
    private final AccountingService accounting;
    private final RiskService risk;
    private final ProjectsService projects;
    private final WorkforceService workforce;
    private final ServiceTicketService serviceTickets;
    private final QuotationService quotations;
    private final SalesService sales;
    private final Clock clock;

    /** Creates the service from the public owning-module contracts.
     * @param platform entity authorization and metadata
     * @param accounting financial reports
     * @param risk inventory aging reports
     * @param projects project searches and cost summaries
     * @param workforce workforce utilization source queries
     * @param serviceTickets Service-owned SLA population snapshot
     * @param quotations accepted quotation cohort and history reads
     * @param sales accepted quote conversion evidence and order pages
     * @param clock report snapshot generation time
     */
    public ReportingServiceImpl(PlatformService platform, AccountingService accounting,
                                RiskService risk, ProjectsService projects, WorkforceService workforce,
                                ServiceTicketService serviceTickets,
                                QuotationService quotations, SalesService sales, Clock clock) {
        this.platform = platform;
        this.accounting = accounting;
        this.risk = risk;
        this.projects = projects;
        this.workforce = workforce;
        this.serviceTickets = serviceTickets;
        this.quotations = quotations;
        this.sales = sales;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public FinancialDashboard financialDashboard(Actor actor, long entityId,
                                                LocalDate startsOn, LocalDate endsOn,
                                                LocalDate asOf) {
        validateDates(startsOn, endsOn, asOf);
        var entity = platform.legalEntity(actor, entityId);
        var profitAndLoss = accounting.profitAndLoss(actor, entityId, startsOn, endsOn);
        var balanceSheet = accounting.balanceSheet(actor, entityId, asOf);
        return new FinancialDashboard(entity, startsOn, endsOn, asOf, profitAndLoss, balanceSheet);
    }

    private static final int PROJECT_MARGIN_PAGE_SIZE = 100;

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public ProjectMarginReport projectMargin(Actor actor, long entityId, ProjectStatus status, int page) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may view project cost and margin estimates.");
        }
        if (entityId < 1 || page < 0 || page > 1000) {
            throw new IllegalArgumentException("Choose a legal entity and a project page from 0 to 1000.");
        }
        var entity = platform.legalEntity(actor, entityId);
        var projectPage = projects.searchProjects(actor, entityId, "", status,
                page, PROJECT_MARGIN_PAGE_SIZE);
        List<ProjectMarginRow> rows = new ArrayList<>();
        for (Project project : projectPage.entries()) {
            rows.add(new ProjectMarginRow(project, projects.costSummary(actor, entityId, project.id())));
        }
        return new ProjectMarginReport(entity, status, page, PROJECT_MARGIN_PAGE_SIZE,
                projectPage.hasNext() && page < 1000, rows);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public InventoryAgingReport inventoryAging(Actor actor, long entityId, LocalDate asOf,
                                               int daysSinceLastMovement) {
        validateInventoryAging(asOf, daysSinceLastMovement);
        var entity = platform.legalEntity(actor, entityId);
        var assessment = risk.obsoleteInventory(actor, entityId, asOf, daysSinceLastMovement);
        return new InventoryAgingReport(entity, assessment);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public OverdueBalancesReport overdueBalances(Actor actor, long entityId, LocalDate asOf) {
        if (asOf == null) {
            throw new IllegalArgumentException("Choose an inclusive aging as-of date.");
        }
        var entity = platform.legalEntity(actor, entityId);
        var balances = risk.overdue(actor, entityId, asOf);
        if (balances == null) {
            throw new IllegalStateException("Risk returned no overdue balance rows.");
        }
        return new OverdueBalancesReport(entity, asOf, balances, OVERDUE_LIMITATION_NOTE);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public WorkforceUtilizationReport workforceUtilization(Actor actor, long entityId,
                                                            LocalDate startsOn, LocalDate endsOn) {
        requireWorkforceAdministrator(actor);
        validateUtilizationDates(entityId, startsOn, endsOn);
        var entity = platform.legalEntity(actor, entityId);
        WorkforceUtilizationTotals source = workforce.workforceUtilizationTotals(actor, entityId, startsOn, endsOn);
        validateUtilizationTotals(source, entityId, startsOn, endsOn);
        UtilizationValues values = utilizationValues(source.scheduledSeconds(),
                source.approvedLeaveScheduledSeconds(), source.approvedWorkedSeconds());
        return new WorkforceUtilizationReport(entity, startsOn, endsOn, source.timeZone(), source.generatedAt(),
                source.scheduledSeconds(), source.approvedLeaveScheduledSeconds(), values.availableSeconds(),
                source.approvedWorkedSeconds(), values.overPlanSeconds(), values.scheduledHours(),
                values.approvedLeaveHours(), values.availableHours(), values.approvedWorkedHours(),
                values.utilizationPercent(), values.overPlanHours(), values.status(), WORKFORCE_LIMITATION_NOTE);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public WorkforceUtilizationDetailPage workforceUtilizationEmployeePage(Actor actor, long entityId,
            LocalDate startsOn, LocalDate endsOn, int page, int size) {
        requireWorkforceAdministrator(actor);
        validateUtilizationDates(entityId, startsOn, endsOn);
        if (page < 0 || page > MAX_DETAIL_PAGE || size < 1 || size > MAX_DETAIL_SIZE) {
            throw new IllegalArgumentException("Choose a utilization page from 0 to 1000 and a size from 1 to 100.");
        }
        platform.legalEntity(actor, entityId);
        WorkforceUtilizationEmployeePage source = workforce.workforceUtilizationEmployeePage(
                actor, entityId, startsOn, endsOn, page, size);
        validateUtilizationPage(source, entityId, startsOn, endsOn, page, size);
        List<WorkforceUtilizationDetailRow> rows = source.rows().stream()
                .map(ReportingServiceImpl::utilizationDetailRow).toList();
        return new WorkforceUtilizationDetailPage(entityId, startsOn, endsOn, source.timeZone(),
                source.generatedAt(), page, size, source.hasNext() && page < MAX_DETAIL_PAGE, rows);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public ServiceSlaExposureReport serviceSlaExposure(Actor actor, long entityId,
            LocalDate startsOn, LocalDate endsOn) {
        requireServiceSlaAdministrator(actor);
        if (entityId < 1 || startsOn == null || endsOn == null || endsOn.isBefore(startsOn)) {
            throw new IllegalArgumentException("Choose a legal entity and an ordered inclusive opening-date range.");
        }
        var entity = platform.legalEntity(actor, entityId);
        ZoneId zone;
        try {
            zone = ZoneId.of(platform.entityTimeZone(actor, entityId));
        } catch (DateTimeException exception) {
            throw new IllegalStateException("Platform returned an invalid entity reporting time zone.", exception);
        }
        Instant generatedAt = clock.instant();
        if (endsOn.isAfter(LocalDate.ofInstant(generatedAt, zone))) {
            throw new IllegalArgumentException("Service SLA report end date cannot be after the entity-local report date.");
        }
        Instant openedAtFromInclusive;
        Instant openedAtBeforeExclusive;
        try {
            openedAtFromInclusive = startsOn.atStartOfDay(zone).toInstant();
            openedAtBeforeExclusive = endsOn.plusDays(1).atStartOfDay(zone).toInstant();
        } catch (DateTimeException exception) {
            throw new IllegalArgumentException("Service SLA report dates are outside the supported range.", exception);
        }
        ServiceSlaBacklogSnapshot source = serviceTickets.slaBacklog(actor, entityId,
                openedAtFromInclusive, openedAtBeforeExclusive, generatedAt);
        if (source == null || source.entityId() != entityId
                || !source.openedAtFromInclusive().equals(openedAtFromInclusive)
                || !source.openedAtBeforeExclusive().equals(openedAtBeforeExclusive)
                || !source.measuredAt().equals(generatedAt)
                || source.eligibleTicketCount() < 0 || source.breachedTicketCount() < 0
                || source.breachedTicketCount() > source.eligibleTicketCount()) {
            throw new IllegalStateException("Service returned an incomplete or out-of-scope SLA population snapshot.");
        }
        long eligible = source.eligibleTicketCount();
        long breached = source.breachedTicketCount();
        ServiceSlaExposureStatus status = eligible == 0
                ? ServiceSlaExposureStatus.NO_ELIGIBLE_TICKETS : ServiceSlaExposureStatus.CALCULATED;
        BigDecimal rate = eligible == 0 ? null
                : BigDecimal.valueOf(breached).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(eligible), DISPLAY_PERCENT_SCALE, RoundingMode.HALF_UP);
        return new ServiceSlaExposureReport(entity.id(), entity.code(), entity.name(), startsOn, endsOn, zone, generatedAt,
                openedAtFromInclusive, openedAtBeforeExclusive, source.sourceSnapshotAt(), eligible, breached,
                eligible - breached, rate, status);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public QuoteConversionReport quoteConversionReport(Actor actor, long entityId, LocalDate acceptedFrom,
            LocalDate acceptedThrough, Instant asOf, int page, int size) {
        Instant generatedAt = clock.instant();
        validateQuoteReportInputs(entityId, acceptedFrom, acceptedThrough, asOf, page, size);
        Instant acceptedFromInclusive = acceptedFrom.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant acceptedBeforeExclusive = endExclusiveUtc(acceptedThrough);
        var entity = platform.legalEntity(actor, entityId);

        List<QuoteConversionRow> rows = new ArrayList<>();
        Set<Long> quoteIds = new HashSet<>();
        long acceptedQuoteCount = -1;
        long maturedQuoteCount = 0;
        long convertedQuoteCount = 0;
        long immatureQuoteCount = 0;
        long sourceIndex = 0;
        long pageStart = (long) page * size;
        long pageEnd = pageStart + size;
        Instant previousAcceptedAt = null;
        long previousQuoteId = 0;

        for (int sourcePageNumber = 0; ; sourcePageNumber++) {
            QuotationPage<AcceptedQuotation> sourcePage = quotations.acceptedQuotes(actor, entityId,
                    acceptedFromInclusive, acceptedBeforeExclusive, sourcePageNumber, QUOTE_SOURCE_PAGE_SIZE);
            validateAcceptedQuotePage(sourcePage, sourcePageNumber, acceptedQuoteCount);
            if (acceptedQuoteCount < 0) {
                acceptedQuoteCount = sourcePage.total();
                if (acceptedQuoteCount > MAX_QUOTE_COHORT_SIZE) {
                    throw new IllegalArgumentException("The selected quotation cohort exceeds "
                            + MAX_QUOTE_COHORT_SIZE + " accepted quotes; narrow the acceptance date range.");
                }
            }
            List<AcceptedQuotation> acceptedBatch = sourcePage.entries();
            List<SalesQuoteConversionSummary> summaries = acceptedBatch.isEmpty() ? List.of()
                    : sales.quoteConversionSummary(actor, entityId, acceptedBatch, asOf);
            validateConversionSummaries(acceptedBatch, summaries);

            for (int index = 0; index < acceptedBatch.size(); index++) {
                AcceptedQuotation accepted = acceptedBatch.get(index);
                validateAcceptedQuote(accepted, acceptedFromInclusive, acceptedBeforeExclusive);
                if (!quoteIds.add(accepted.quoteId())) {
                    throw new IllegalStateException("Quotations returned a duplicate accepted quote.");
                }
                if (previousAcceptedAt != null && (accepted.acceptedAt().isBefore(previousAcceptedAt)
                        || accepted.acceptedAt().equals(previousAcceptedAt) && accepted.quoteId() <= previousQuoteId)) {
                    throw new IllegalStateException("Quotations returned accepted quotes out of deterministic order.");
                }
                previousAcceptedAt = accepted.acceptedAt();
                previousQuoteId = accepted.quoteId();

                Instant maturityAt = maturityAt(accepted.acceptedAt());
                boolean matured = !maturityAt.isAfter(asOf);
                boolean converted = summaries.get(index).hasOrderWithin30Days();
                if (matured) {
                    maturedQuoteCount++;
                    if (converted) convertedQuoteCount++;
                } else {
                    immatureQuoteCount++;
                }
                if (sourceIndex >= pageStart && sourceIndex < pageEnd) {
                    rows.add(new QuoteConversionRow(accepted.quoteId(), accepted.reference(),
                            accepted.revisionNumber(), accepted.acceptedAt(), maturityAt, accepted.currency(),
                            accepted.acceptedTotal(), matured, converted));
                }
                sourceIndex++;
            }
            if (!sourcePage.hasNext()) break;
            if (sourcePageNumber == MAX_DETAIL_PAGE) {
                throw new IllegalStateException("Quotations did not finish the bounded accepted cohort.");
            }
        }
        if (acceptedQuoteCount < 0 || sourceIndex != acceptedQuoteCount
                || maturedQuoteCount + immatureQuoteCount != acceptedQuoteCount) {
            throw new IllegalStateException("Quotations returned an incomplete accepted-quote cohort.");
        }
        QuoteConversionRateStatus status = maturedQuoteCount == 0
                ? QuoteConversionRateStatus.NO_DATA : QuoteConversionRateStatus.CALCULATED;
        BigDecimal rate = status == QuoteConversionRateStatus.NO_DATA ? null
                : BigDecimal.valueOf(convertedQuoteCount).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(maturedQuoteCount), DISPLAY_PERCENT_SCALE, RoundingMode.HALF_UP);
        return new QuoteConversionReport(entity, acceptedFrom, acceptedThrough, asOf, generatedAt,
                acceptedQuoteCount, maturedQuoteCount, convertedQuoteCount, immatureQuoteCount,
                rate, status, page, size, (long) (page + 1) * size < acceptedQuoteCount, rows);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ,
            propagation = Propagation.REQUIRES_NEW)
    public QuoteConversionOrderPage quoteConversionOrders(Actor actor, long entityId, long quoteId, Instant asOf,
                                                           int page, int size) {
        Instant generatedAt = clock.instant();
        validateQuoteDetailInputs(entityId, quoteId, asOf, page, size);
        platform.legalEntity(actor, entityId);
        AcceptedQuotation accepted = acceptedQuote(actor, entityId, quoteId);
        SalesPage<SalesOrder> sourcePage = sales.quoteConversionOrders(actor, entityId, accepted, asOf, page, size);
        validateSalesOrderPage(sourcePage, page, size);
        Instant maturityAt = maturityAt(accepted.acceptedAt());
        List<QuoteConversionOrderRow> rows = sourcePage.entries().stream().map(order -> {
            validateQuoteOrder(order, entityId, accepted, maturityAt, asOf);
            return new QuoteConversionOrderRow(order.id(), order.reference(), order.createdAt(), order.orderDate(),
                    order.status().name(), order.quotationConversionId(), order.currency(), order.grossAmount());
        }).toList();
        return new QuoteConversionOrderPage(entityId, accepted.quoteId(), accepted.reference(),
                accepted.revisionNumber(), accepted.acceptedAt(), asOf, generatedAt, page, size,
                sourcePage.total(), sourcePage.hasNext(), rows);
    }

    private AcceptedQuotation acceptedQuote(Actor actor, long entityId, long quoteId) {
        List<QuotationHistory> acceptedEvents = quotations.history(actor, entityId, quoteId).stream()
                .filter(event -> event.status() == QuotationStatus.ACCEPTED).toList();
        if (acceptedEvents.size() != 1 || acceptedEvents.getFirst().changedAt() == null) {
            throw new IllegalArgumentException("The quotation has no unique accepted revision.");
        }
        QuotationHistory acceptedEvent = acceptedEvents.getFirst();
        Instant from;
        Instant before;
        try {
            from = acceptedEvent.changedAt().minusSeconds(1);
            before = acceptedEvent.changedAt().plusSeconds(1);
        } catch (DateTimeException exception) {
            throw new IllegalArgumentException("The accepted quotation event time is outside the supported range.",
                    exception);
        }
        long expectedTotal = -1;
        for (int pageNumber = 0; ; pageNumber++) {
            QuotationPage<AcceptedQuotation> page = quotations.acceptedQuotes(actor, entityId, from, before,
                    pageNumber, QUOTE_SOURCE_PAGE_SIZE);
            validateAcceptedQuotePage(page, pageNumber, expectedTotal);
            if (expectedTotal < 0) {
                expectedTotal = page.total();
                if (expectedTotal > MAX_QUOTE_COHORT_SIZE) {
                    throw new IllegalStateException("Accepted-time lookup exceeds the bounded quotation page limit.");
                }
            }
            AcceptedQuotation match = page.entries().stream()
                    .filter(candidate -> candidate.quoteId() == quoteId).findFirst().orElse(null);
            if (match != null) {
                validateAcceptedQuote(match, from, before);
                if (match.revisionNumber() != acceptedEvent.revisionNumber()
                        || !match.acceptedAt().equals(acceptedEvent.changedAt())) {
                    throw new IllegalStateException("Quotations returned an accepted quote inconsistent with its history.");
                }
                return match;
            }
            if (!page.hasNext()) break;
            if (pageNumber == MAX_DETAIL_PAGE) {
                throw new IllegalStateException("Quotations did not finish the bounded accepted-quote lookup.");
            }
        }
        throw new IllegalArgumentException("The accepted quotation is not available in this entity.");
    }

    private static void validateQuoteReportInputs(long entityId, LocalDate acceptedFrom, LocalDate acceptedThrough,
                                                  Instant asOf, int page, int size) {
        if (entityId < 1 || acceptedFrom == null || acceptedThrough == null || acceptedThrough.isBefore(acceptedFrom)
                || asOf == null || page < 0 || page > MAX_DETAIL_PAGE || size < 1 || size > MAX_DETAIL_SIZE) {
            throw new IllegalArgumentException("Choose an entity, ordered UTC acceptance dates, as-of instant, "
                    + "page from 0 to 1000 and size from 1 to 100.");
        }
    }

    private static void validateQuoteDetailInputs(long entityId, long quoteId, Instant asOf, int page, int size) {
        if (entityId < 1 || quoteId < 1 || asOf == null
                || page < 0 || page > MAX_DETAIL_PAGE || size < 1 || size > MAX_DETAIL_SIZE) {
            throw new IllegalArgumentException("Choose an entity, accepted quote, as-of instant, "
                    + "page from 0 to 1000 and size from 1 to 100.");
        }
    }

    private static Instant endExclusiveUtc(LocalDate inclusiveThrough) {
        try {
            return inclusiveThrough.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        } catch (DateTimeException exception) {
            throw new IllegalArgumentException("The inclusive acceptance end date is outside the supported range.",
                    exception);
        }
    }

    private static void validateAcceptedQuotePage(QuotationPage<AcceptedQuotation> page, int pageNumber,
                                                  long expectedTotal) {
        if (page == null || page.page() != pageNumber || page.size() != QUOTE_SOURCE_PAGE_SIZE
                || page.total() < 0 || page.entries().size() > QUOTE_SOURCE_PAGE_SIZE
                || expectedTotal >= 0 && page.total() != expectedTotal
                || page.entries().isEmpty() && page.hasNext()
                || page.hasNext() != ((long) (pageNumber + 1) * QUOTE_SOURCE_PAGE_SIZE < page.total())) {
            throw new IllegalStateException("Quotations returned an inconsistent accepted-quote page.");
        }
    }

    private static void validateAcceptedQuote(AcceptedQuotation quote, Instant from, Instant before) {
        if (quote == null || quote.quoteId() < 1 || quote.reference() == null || quote.reference().isBlank()
                || quote.revisionNumber() < 1 || quote.acceptedAt() == null
                || quote.acceptedAt().isBefore(from) || !quote.acceptedAt().isBefore(before)
                || quote.currency() == null || !quote.currency().matches("[A-Z]{3}")
                || quote.acceptedTotal() == null || quote.acceptedTotal().signum() < 0) {
            throw new IllegalStateException("Quotations returned invalid or out-of-range accepted-quote data.");
        }
    }

    private static void validateConversionSummaries(List<AcceptedQuotation> quotes,
                                                    List<SalesQuoteConversionSummary> summaries) {
        if (summaries == null || summaries.size() != quotes.size()) {
            throw new IllegalStateException("Sales did not return one conversion summary for every accepted quote.");
        }
        for (int index = 0; index < quotes.size(); index++) {
            AcceptedQuotation quote = quotes.get(index);
            SalesQuoteConversionSummary summary = summaries.get(index);
            if (summary == null || summary.quoteId() != quote.quoteId()
                    || summary.revisionNumber() != quote.revisionNumber()
                    || !summary.acceptedAt().equals(quote.acceptedAt())) {
                throw new IllegalStateException("Sales returned conversion evidence for a different accepted quote.");
            }
        }
    }

    private static Instant maturityAt(Instant acceptedAt) {
        try {
            return acceptedAt.plus(QUOTE_OBSERVATION_WINDOW);
        } catch (DateTimeException | ArithmeticException exception) {
            throw new IllegalStateException("Quotations returned an accepted event time outside the report range.",
                    exception);
        }
    }

    private static void validateSalesOrderPage(SalesPage<SalesOrder> page, int pageNumber, int size) {
        if (page == null || page.total() < 0 || page.entries().size() > size
                || page.hasNext() != ((long) (pageNumber + 1) * size < page.total())
                || page.total() > MAX_QUOTE_COHORT_SIZE) {
            throw new IllegalStateException("Sales returned an inconsistent quote-order detail page.");
        }
    }

    private static void validateQuoteOrder(SalesOrder order, long entityId, AcceptedQuotation accepted,
                                           Instant maturityAt, Instant asOf) {
        if (order == null || order.id() < 1 || order.entityId() != entityId || order.quotationId() == null
                || order.quotationId() != accepted.quoteId() || order.quotationRevision() == null
                || order.quotationRevision() != accepted.revisionNumber() || order.quotationConversionId() == null
                || order.reference() == null || order.reference().isBlank() || order.createdAt() == null
                || order.orderDate() == null || order.status() == null
                || order.createdAt().isBefore(accepted.acceptedAt())
                || !order.createdAt().isBefore(maturityAt) || order.createdAt().isAfter(asOf)
                || order.currency() == null || !order.currency().matches("[A-Z]{3}")
                || order.grossAmount() == null || order.grossAmount().signum() < 0) {
            throw new IllegalStateException("Sales returned an out-of-scope quote conversion order.");
        }
    }

    private static WorkforceUtilizationDetailRow utilizationDetailRow(WorkforceUtilizationEmployee employee) {
        UtilizationValues values = utilizationValues(employee.scheduledSeconds(),
                employee.approvedLeaveScheduledSeconds(), employee.approvedWorkedSeconds());
        return new WorkforceUtilizationDetailRow(employee.employeeId(), employee.reference(), employee.displayName(),
                employee.scheduledSeconds(), employee.approvedLeaveScheduledSeconds(), values.availableSeconds(),
                employee.approvedWorkedSeconds(), values.overPlanSeconds(), values.scheduledHours(),
                values.approvedLeaveHours(), values.availableHours(), values.approvedWorkedHours(),
                values.utilizationPercent(), values.overPlanHours(), values.status());
    }

    private static UtilizationValues utilizationValues(long scheduledSeconds, long approvedLeaveSeconds,
                                                       long approvedWorkedSeconds) {
        if (scheduledSeconds < 0 || approvedLeaveSeconds < 0 || approvedLeaveSeconds > scheduledSeconds
                || approvedWorkedSeconds < 0) {
            throw new IllegalStateException("Workforce returned invalid utilization source totals.");
        }
        long availableSeconds = scheduledSeconds - approvedLeaveSeconds;
        long overPlanSeconds = Math.max(0, approvedWorkedSeconds - availableSeconds);
        WorkforceUtilizationStatus status = availableSeconds == 0
                ? WorkforceUtilizationStatus.NO_SCHEDULED_AVAILABILITY : WorkforceUtilizationStatus.CALCULATED;
        BigDecimal utilizationPercent = availableSeconds == 0 ? null
                : BigDecimal.valueOf(approvedWorkedSeconds).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(availableSeconds), DISPLAY_PERCENT_SCALE, RoundingMode.HALF_UP);
        return new UtilizationValues(availableSeconds, overPlanSeconds,
                displayHours(scheduledSeconds), displayHours(approvedLeaveSeconds), displayHours(availableSeconds),
                displayHours(approvedWorkedSeconds), utilizationPercent, displayHours(overPlanSeconds), status);
    }

    private static BigDecimal displayHours(long seconds) {
        return BigDecimal.valueOf(seconds).divide(BigDecimal.valueOf(3_600), DISPLAY_HOUR_SCALE,
                RoundingMode.HALF_UP);
    }

    private void validateUtilizationTotals(WorkforceUtilizationTotals source, long entityId,
                                          LocalDate startsOn, LocalDate endsOn) {
        if (source == null || source.entityId() != entityId || !startsOn.equals(source.startsOn())
                || !endsOn.equals(source.endsOn()) || source.timeZone() == null || source.generatedAt() == null) {
            throw new IllegalStateException("Workforce returned missing or out-of-scope utilization totals.");
        }
        utilizationValues(source.scheduledSeconds(), source.approvedLeaveScheduledSeconds(),
                source.approvedWorkedSeconds());
    }

    private void validateUtilizationPage(WorkforceUtilizationEmployeePage source, long entityId,
                                         LocalDate startsOn, LocalDate endsOn, int page, int size) {
        if (source == null || source.entityId() != entityId || !startsOn.equals(source.startsOn())
                || !endsOn.equals(source.endsOn()) || source.timeZone() == null || source.generatedAt() == null
                || source.page() != page || source.size() != size || source.rows().size() > size) {
            throw new IllegalStateException("Workforce returned a missing or out-of-scope utilization page.");
        }
        source.rows().forEach(ReportingServiceImpl::utilizationDetailRow);
    }

    private static void validateUtilizationDates(long entityId, LocalDate startsOn, LocalDate endsOn) {
        if (entityId < 1 || startsOn == null || endsOn == null || endsOn.isBefore(startsOn)) {
            throw new IllegalArgumentException("Choose a legal entity and an ordered inclusive date range.");
        }
    }

    private static void requireWorkforceAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may view workforce utilization.");
        }
    }

    private static void requireServiceSlaAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may view entity-wide Service SLA exposure.");
        }
    }

    private static void validateDates(LocalDate startsOn, LocalDate endsOn, LocalDate asOf) {
        if (startsOn == null || endsOn == null || asOf == null
                || startsOn.isAfter(endsOn) || endsOn.isAfter(asOf)) {
            throw new IllegalArgumentException("Choose a valid inclusive reporting date range.");
        }
    }

    private static void validateInventoryAging(LocalDate asOf, int daysSinceLastMovement) {
        if (asOf == null || daysSinceLastMovement < 0) {
            throw new IllegalArgumentException("Choose an as-of date and a non-negative movement-age threshold.");
        }
    }
}