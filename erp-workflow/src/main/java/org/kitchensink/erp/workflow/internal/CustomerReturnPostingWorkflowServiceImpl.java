// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLine;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentPage;
import org.kitchensink.erp.fulfillment.api.FulfillmentReturn;
import org.kitchensink.erp.fulfillment.api.FulfillmentReturnLine;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.FulfillmentStockEffect;
import org.kitchensink.erp.fulfillment.api.ReturnCondition;
import org.kitchensink.erp.fulfillment.api.Shipment;
import org.kitchensink.erp.fulfillment.api.StockEffectType;
import org.kitchensink.erp.platform.api.FiscalPeriod;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.sales.api.SalesOrder;
import org.kitchensink.erp.sales.api.SalesOrderLine;
import org.kitchensink.erp.sales.api.SalesPage;
import org.kitchensink.erp.sales.api.SalesReturnAuthorization;
import org.kitchensink.erp.sales.api.SalesReturnLine;
import org.kitchensink.erp.sales.api.SalesReturnStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.workflow.api.CustomerReturnPostingLine;
import org.kitchensink.erp.workflow.api.CustomerReturnPostingResult;
import org.kitchensink.erp.workflow.api.CustomerReturnPostingWorkflowService;
import org.kitchensink.erp.workflow.api.MovementLineCostPosting;
import org.kitchensink.erp.workflow.api.MovementCostPostingStatus;
import org.kitchensink.erp.workflow.api.ShipmentCostPostingRun;
import org.kitchensink.erp.workflow.api.ShipmentPostingWorkflowService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.SqlParameterValue;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Coordinates inspected customer-return effects with their original shipment-line COGS postings. */
public class CustomerReturnPostingWorkflowServiceImpl implements CustomerReturnPostingWorkflowService {
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);
    private static final String RETURN_COGS_SOURCE_TYPE = "CUST-RETURN-COGS";
    private static final Comparator<SourceKey> SOURCE_ORDER = Comparator.comparingLong(SourceKey::movementId)
            .thenComparingInt(SourceKey::lineNumber);

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final SalesService sales;
    private final CatalogService catalog;
    private final FulfillmentService fulfillment;
    private final ShipmentPostingWorkflowService shipmentPosting;
    private final AccountingService accounting;
    private final Clock clock;

    /** Creates the public-contract-only customer-return cost reversal coordinator.
     * @param jdbc transaction-aware access to Workflow-owned return evidence
     * @param platform entity authority, functional currency, periods and audit trail
     * @param sales approved return and original Sales line owner
     * @param catalog Sales-to-base-unit conversion and SKU owner
     * @param fulfillment inspected disposition and original shipment-effect owner
     * @param shipmentPosting existing immutable shipment COGS outcome owner
     * @param accounting posted source-journal guards, mapped roles and return-journal owner
     * @param clock controlled source of the immutable Workflow recording instant
     */
    public CustomerReturnPostingWorkflowServiceImpl(JdbcTemplate jdbc, PlatformService platform, SalesService sales,
            CatalogService catalog, FulfillmentService fulfillment,
            ShipmentPostingWorkflowService shipmentPosting, AccountingService accounting, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.platform = Objects.requireNonNull(platform);
        this.sales = Objects.requireNonNull(sales);
        this.catalog = Objects.requireNonNull(catalog);
        this.fulfillment = Objects.requireNonNull(fulfillment);
        this.shipmentPosting = Objects.requireNonNull(shipmentPosting);
        this.accounting = Objects.requireNonNull(accounting);
        this.clock = Objects.requireNonNull(clock);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public CustomerReturnPostingResult postReturnDispositionAndReverseCogs(Actor actor, long entityId,
            long fulfillmentReturnId, long destinationBinId, LocalDate dispositionDate) {
        authorize(actor, entityId, fulfillmentReturnId, destinationBinId, dispositionDate);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        // All participating writers lock this row before module-owned source rows; it fences reversal and disposition.
        lockEntity(entityId);
        CustomerReturnPostingResult prior = storedResultOrNull(entityId, fulfillmentReturnId);
        if (prior != null) {
            if (prior.destinationBinId() != destinationBinId || !prior.dispositionDate().equals(dispositionDate)) {
                throw new IllegalArgumentException("Customer return already has a different Workflow disposition.");
            }
            return prior;
        }

        FulfillmentReturn receipt = fulfillment.returnDocument(actor, entityId, fulfillmentReturnId);
        if (receipt.entityId() != entityId || receipt.id() != fulfillmentReturnId) {
            throw new IllegalArgumentException("Fulfillment return does not belong to the requested entity.");
        }
        if ("POSTED".equals(receipt.status())) {
            throw new IllegalArgumentException("Previously posted physical-only returns require a separate recovery path.");
        }
        if (!"INSPECTED".equals(receipt.status())) {
            throw new IllegalArgumentException("Only a fully inspected Fulfillment return can be dispositioned.");
        }
        SalesReturnAuthorization authorization = sales.returnAuthorization(actor, entityId, receipt.salesReturnId());
        SalesOrder order = sales.order(actor, entityId, authorization.orderId());
        PlannedReturn planned = validateReturn(actor, entity, receipt, authorization, order);
        Map<SourceKey, FulfillmentStockEffect> originalEffects = originalShipmentEffects(actor, entity, order,
                planned, dispositionDate);
        Map<SourceKey, PriorSource> priorEffects = priorReturnEffects(actor, entityId, order, receipt.id(), originalEffects);
        Map<SourceKey, FulfillmentStockEffect> availableEffects = availableSourceEffects(originalEffects,
                priorEffects, planned);
        Map<SourceKey, CandidateSource> sources = resolveShipmentPostings(actor, entity, availableEffects);
        LockedSources lockedSources = lockAndValidateSourceJournals(actor, entity, sources);
        sources = lockedSources.sources();
        AccountMappings mappings = lockedSources.mappings();
        requireNoReturnJournal(actor, entityId, receipt.id());
        requireOpenPeriod(actor, entityId, dispositionDate);

        fulfillment.postReturnDisposition(actor, entityId, receipt.id(), destinationBinId, dispositionDate);
        List<FulfillmentStockEffect> returnEffects = fulfillment.returnStockEffects(actor, entityId, receipt.id());
        List<CustomerReturnPostingLine> resultLines = validateDisposition(entity, receipt, planned,
                returnEffects, sources, priorEffects, destinationBinId, dispositionDate);
        BigDecimal restockedQuantity = resultLines.stream().map(CustomerReturnPostingLine::stockQuantityChange)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal scrappedQuantity = resultLines.stream()
                .map(line -> line.quantity().subtract(line.stockQuantityChange()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal restoredValue = resultLines.stream().map(CustomerReturnPostingLine::stockValueChange)
                .reduce(ZERO, BigDecimal::add);
        Long journalId = restoredValue.signum() == 0 ? null
                : postReturnJournal(actor, entity, receipt, dispositionDate, restoredValue, mappings);
        Instant recordedAt = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        CustomerReturnPostingResult result = new CustomerReturnPostingResult(entityId, receipt.id(),
                receipt.reference(), authorization.id(), authorization.reference(), order.id(), order.reference(),
                destinationBinId, dispositionDate, restockedQuantity, scrappedQuantity, restoredValue,
                entity.currency(), journalId, recordedAt, resultLines);
        persist(actor, result);
        platform.recordAuditEvent(actor, "Workflow posted customer return " + receipt.reference()
                + " with Inventory value " + restoredValue + " and COGS reversal journal " + journalId + ".");
        return storedResult(entityId, receipt.id());
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public CustomerReturnPostingResult customerReturnPostingResult(Actor actor, long entityId,
                                                                    long fulfillmentReturnId) {
        authorizeRead(actor, entityId, fulfillmentReturnId);
        platform.legalEntity(actor, entityId);
        return storedResult(entityId, fulfillmentReturnId);
    }

    private PlannedReturn validateReturn(Actor actor, LegalEntity entity, FulfillmentReturn receipt,
                                         SalesReturnAuthorization authorization, SalesOrder order) {
        if (authorization.status() != SalesReturnStatus.APPROVED || authorization.orderId() != order.id()
                || order.entityId() != entity.id() || !receipt.salesReturnReference().equals(authorization.reference())
                || order.lines().isEmpty() || receipt.lines().isEmpty()) {
            throw new IllegalArgumentException("Fulfillment return requires its approved same-entity Sales source.");
        }
        Map<Integer, SalesOrderLine> orderLines = order.lines().stream()
                .collect(java.util.stream.Collectors.toMap(SalesOrderLine::lineNumber, line -> line));
        Map<Integer, SalesReturnLine> authorizedLines = authorization.lines().stream()
                .collect(java.util.stream.Collectors.toMap(SalesReturnLine::lineNumber, line -> line));
        Map<Integer, PlannedLine> plannedLines = new LinkedHashMap<>();
        for (FulfillmentReturnLine line : receipt.lines()) {
            SalesOrderLine orderLine = orderLines.get(line.salesLineNumber());
            SalesReturnLine authorized = authorizedLines.get(line.salesLineNumber());
            if (orderLine == null || authorized == null || plannedLines.containsKey(line.salesLineNumber())
                    || line.condition() == null || line.condition() == ReturnCondition.PENDING
                    || !line.skuCode().equals(orderLine.skuCode()) || !line.skuCode().equals(authorized.skuCode())
                    || line.quantity().signum() <= 0 || line.quantity().compareTo(authorized.authorizedQuantity()) > 0
                    || line.quantity().compareTo(authorized.shippedQuantity()) > 0) {
                throw new IllegalArgumentException("Inspected Fulfillment line does not match its approved Sales quantity.");
            }
            CatalogSku sku = catalog.sku(actor, entity.id(), orderLine.skuId());
            if (sku.entityId() != entity.id() || sku.id() != orderLine.skuId()) {
                throw new IllegalArgumentException("Return Sales line has no same-entity Catalog SKU.");
            }
            BigDecimal baseQuantity = catalog.convertQuantity(actor, entity.id(), line.quantity(),
                    orderLine.unitCode(), sku.unitCode());
            if (baseQuantity.signum() <= 0 || baseQuantity.scale() > 6) {
                throw new IllegalArgumentException("Fulfillment return quantity cannot be represented in base units.");
            }
            StockEffectType disposition = line.condition() == ReturnCondition.RESTOCKABLE
                    ? StockEffectType.RETURN_RESTOCK : StockEffectType.RETURN_SCRAP;
            plannedLines.put(line.salesLineNumber(), new PlannedLine(line, sku, baseQuantity, disposition));
        }
        if (plannedLines.size() != receipt.lines().size()) {
            throw new IllegalArgumentException("Fulfillment return has duplicate or missing Sales lines.");
        }
        return new PlannedReturn(Map.copyOf(plannedLines));
    }

    private Map<SourceKey, FulfillmentStockEffect> originalShipmentEffects(Actor actor, LegalEntity entity,
            SalesOrder order, PlannedReturn planned, LocalDate dispositionDate) {
        Map<SourceKey, FulfillmentStockEffect> effects = new HashMap<>();
        for (int page = 0; ; page++) {
            FulfillmentPage<Shipment> shipments = fulfillment.searchShipments(actor, entity.id(),
                    order.reference(), null, page, 100);
            for (Shipment shipment : shipments.entries()) {
                if (shipment.entityId() != entity.id() || shipment.salesOrderId() != order.id()) continue;
                for (FulfillmentStockEffect effect : fulfillment.shipmentStockEffects(actor, entity.id(), shipment.id())) {
                    if (!planned.lines().containsKey(effect.salesLineNumber())) continue;
                    if (effect.entityId() != entity.id() || effect.shipmentId() != shipment.id()
                            || effect.returnId() != null || effect.type() != StockEffectType.SHIPMENT_ISSUE
                            || effect.sourceIssueMovementId() != effect.inventoryMovementId()
                            || effect.sourceIssueMovementLineNumber() != effect.inventoryMovementLineNumber()
                            || effect.skuId() != planned.lines().get(effect.salesLineNumber()).sku().id()
                            || !effect.currency().equals(entity.currency()) || effect.quantity().signum() <= 0
                            || effect.stockQuantityChange().compareTo(effect.quantity().negate()) != 0
                            || effect.stockValueChange().signum() > 0
                            || effect.movementDate().isAfter(dispositionDate)) {
                        throw new IllegalArgumentException("Original Fulfillment shipment effect is inconsistent.");
                    }
                    SourceKey key = new SourceKey(effect.sourceIssueMovementId(),
                            effect.sourceIssueMovementLineNumber());
                    if (effects.putIfAbsent(key, effect) != null) {
                        throw new IllegalStateException("A shipment issue line has duplicate public stock effects.");
                    }
                }
            }
            if (!shipments.hasNext()) break;
        }
        for (PlannedLine line : planned.lines().values()) {
            BigDecimal shippedBase = effects.values().stream()
                    .filter(effect -> effect.salesLineNumber() == line.receiptLine().salesLineNumber())
                    .map(FulfillmentStockEffect::quantity).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (shippedBase.compareTo(line.baseQuantity()) < 0) {
                throw new IllegalArgumentException("Return quantity exceeds public original shipment-line evidence.");
            }
        }
        return effects;
    }

    private Map<SourceKey, PriorSource> priorReturnEffects(Actor actor, long entityId, SalesOrder order,
            long currentReturnId, Map<SourceKey, FulfillmentStockEffect> originalEffects) {
        Map<SourceKey, PriorSource> prior = new HashMap<>();
        for (int page = 0; ; page++) {
            SalesPage<SalesReturnAuthorization> authorizations = sales.searchReturns(actor, entityId,
                    order.reference(), null, page, 100);
            for (SalesReturnAuthorization authorization : authorizations.entries()) {
                if (authorization.orderId() != order.id()) continue;
                for (int returnPage = 0; ; returnPage++) {
                    FulfillmentPage<FulfillmentReturn> receipts = fulfillment.searchReturns(actor, entityId,
                            authorization.reference(), "POSTED", returnPage, 100);
                    for (FulfillmentReturn receipt : receipts.entries()) {
                        if (receipt.id() == currentReturnId || receipt.salesReturnId() != authorization.id()) continue;
                        List<FulfillmentStockEffect> effects = fulfillment.returnStockEffects(actor, entityId,
                                receipt.id());
                        boolean relevant = effects.stream().anyMatch(effect -> originalEffects.containsKey(
                                new SourceKey(effect.sourceIssueMovementId(), effect.sourceIssueMovementLineNumber())));
                        if (!relevant) continue;
                        CustomerReturnPostingResult saved = storedResultOrNull(entityId, receipt.id());
                        if (saved == null) {
                            throw new IllegalArgumentException("A prior physical-only return uses an original shipment source; "
                                    + "legacy recovery is required before another return can be posted.");
                        }
                        if (saved.lines().size() != effects.size()) {
                            throw new IllegalStateException("Prior Workflow mapping does not cover every Fulfillment effect.");
                        }
                        for (CustomerReturnPostingLine savedLine : saved.lines()) {
                            SourceKey key = new SourceKey(savedLine.sourceIssueMovementId(),
                                    savedLine.sourceIssueMovementLineNumber());
                            if (!originalEffects.containsKey(key)) continue;
                            PriorSource existing = prior.get(key);
                            if (existing != null && (existing.sourcePostingStatus() != savedLine.sourcePostingStatus()
                                    || !Objects.equals(existing.sourceCogsJournalId(), savedLine.sourceCogsJournalId())
                                    || existing.sourceCogsAmount().compareTo(savedLine.sourceCogsAmount()) != 0)) {
                                throw new IllegalStateException("Prior return mappings disagree about their source COGS line.");
                            }
                            prior.put(key, new PriorSource(
                                    (existing == null ? BigDecimal.ZERO : existing.returnedQuantity())
                                            .add(savedLine.quantity()),
                                    (existing == null ? ZERO : existing.restockedValue())
                                            .add(savedLine.stockValueChange()),
                                    savedLine.sourcePostingStatus(), savedLine.sourceCogsJournalId(),
                                    savedLine.sourceCogsAmount()));
                        }
                    }
                    if (!receipts.hasNext()) break;
                }
            }
            if (!authorizations.hasNext()) return Map.copyOf(prior);
        }
    }


    private Map<SourceKey, FulfillmentStockEffect> availableSourceEffects(
            Map<SourceKey, FulfillmentStockEffect> original, Map<SourceKey, PriorSource> prior, PlannedReturn planned) {
        Map<SourceKey, FulfillmentStockEffect> available = new HashMap<>();
        for (Map.Entry<SourceKey, FulfillmentStockEffect> entry : original.entrySet()) {
            PriorSource previous = prior.get(entry.getKey());
            BigDecimal returned = previous == null ? BigDecimal.ZERO : previous.returnedQuantity();
            if (returned.compareTo(entry.getValue().quantity()) > 0) {
                throw new IllegalStateException("Prior return quantities exceed their original shipment issue line.");
            }
            if (returned.compareTo(entry.getValue().quantity()) < 0) available.put(entry.getKey(), entry.getValue());
        }
        for (PlannedLine line : planned.lines().values()) {
            BigDecimal remaining = available.entrySet().stream()
                    .filter(entry -> entry.getValue().salesLineNumber() == line.receiptLine().salesLineNumber())
                    .map(entry -> entry.getValue().quantity().subtract(
                            prior.containsKey(entry.getKey()) ? prior.get(entry.getKey()).returnedQuantity()
                                    : BigDecimal.ZERO))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            if (remaining.compareTo(line.baseQuantity()) < 0) {
                throw new IllegalArgumentException("Insufficient unreturned shipment quantity for this disposition.");
            }
        }
        return available;
    }

    private Map<SourceKey, CandidateSource> resolveShipmentPostings(Actor actor, LegalEntity entity,
            Map<SourceKey, FulfillmentStockEffect> available) {
        Map<Long, ShipmentCostPostingRun> runs = new HashMap<>();
        Map<SourceKey, CandidateSource> sources = new HashMap<>();
        for (Map.Entry<SourceKey, FulfillmentStockEffect> entry : available.entrySet().stream()
                .sorted(Map.Entry.comparingByKey(SOURCE_ORDER)).toList()) {
            FulfillmentStockEffect effect = entry.getValue();
            ShipmentCostPostingRun run = runs.get(effect.shipmentId());
            if (run == null) {
                run = shipmentPosting.confirmShipmentAndPostCogs(actor, entity.id(), effect.shipmentId(),
                        effect.movementDate());
                runs.put(effect.shipmentId(), run);
            }
            if (run.entityId() != entity.id() || run.shipmentId() != effect.shipmentId()
                    || !run.shippedOn().equals(effect.movementDate())) {
                throw new IllegalArgumentException("Original shipment Workflow run does not match its physical effect.");
            }
            MovementLineCostPosting posting = run.postings().stream()
                    .filter(line -> line.inventoryMovementId() == effect.sourceIssueMovementId()
                            && line.movementLineNumber() == effect.sourceIssueMovementLineNumber())
                    .findFirst().orElseThrow(() -> new IllegalArgumentException(
                            "Original shipment has no Workflow cost outcome for this Inventory issue line."));
            BigDecimal expectedCost = effect.stockValueChange().negate();
            if (posting.inventoryMovementId() != effect.inventoryMovementId()
                    || posting.movementLineNumber() != effect.inventoryMovementLineNumber()
                    || !posting.movementDate().equals(effect.movementDate())
                    || !posting.currency().equals(effect.currency())
                    || posting.cogsAmount().compareTo(expectedCost) != 0
                    || posting.status() == MovementCostPostingStatus.POSTED
                    && (posting.journalId() == null || posting.journalId() < 1 || posting.cogsAmount().signum() <= 0)
                    || posting.status() == MovementCostPostingStatus.NO_VALUE
                    && (posting.journalId() != null || posting.cogsAmount().signum() != 0)) {
                throw new IllegalArgumentException("Saved shipment cost outcome differs from the original Inventory issue.");
            }
            sources.put(entry.getKey(), new CandidateSource(effect, run, posting));
        }
        return sources;
    }

    private LockedSources lockAndValidateSourceJournals(Actor actor, LegalEntity entity,
                                                         Map<SourceKey, CandidateSource> sources) {
        List<CandidateSource> posted = sources.values().stream()
                .filter(source -> source.posting().status() == MovementCostPostingStatus.POSTED)
                .sorted(Comparator.comparingLong(source -> source.posting().journalId())).toList();
        if (posted.isEmpty()) return new LockedSources(sources, null);
        AccountingAccount inventoryAccount = requireAccount(actor, entity.id(), AccountRole.INVENTORY, AccountType.ASSET);
        AccountingAccount cogsAccount = requireAccount(actor, entity.id(), AccountRole.COGS, AccountType.EXPENSE);
        Map<Long, JournalEntry> locked = new LinkedHashMap<>();
        for (CandidateSource source : posted) {
            long journalId = source.posting().journalId();
            locked.computeIfAbsent(journalId, id -> accounting.lockPostedSourceJournal(actor, entity.id(), id));
        }
        Map<SourceKey, CandidateSource> verified = new HashMap<>(sources);
        for (Map.Entry<SourceKey, CandidateSource> entry : sources.entrySet()) {
            CandidateSource source = entry.getValue();
            if (source.posting().status() != MovementCostPostingStatus.POSTED) continue;
            JournalEntry journal = locked.get(source.posting().journalId());
            FulfillmentStockEffect effect = source.effect();
            if (journal.id() != source.posting().journalId() || journal.entityId() != entity.id()
                    || journal.status() != JournalStatus.POSTED || journal.reversalOfId() != null
                    || journal.reversedById() != null || !"SHIPMENT_COGS".equals(journal.sourceType())
                    || !(effect.inventoryMovementId() + ":" + effect.inventoryMovementLineNumber())
                    .equals(journal.sourceReference()) || !journal.journalDate().equals(effect.movementDate())
                    || !journal.currency().equals(entity.currency()) || journal.lines().size() != 2) {
                throw new IllegalArgumentException("Original shipment COGS journal is missing, reversed or inconsistent.");
            }
            JournalLine cogsDebit = journal.lines().stream()
                    .filter(line -> line.accountId() == cogsAccount.id()).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Source journal does not use mapped COGS."));
            JournalLine inventoryCredit = journal.lines().stream()
                    .filter(line -> line.accountId() == inventoryAccount.id()).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Source journal does not use mapped Inventory."));
            if (cogsDebit.debit().compareTo(source.posting().cogsAmount()) != 0
                    || cogsDebit.credit().signum() != 0 || inventoryCredit.debit().signum() != 0
                    || inventoryCredit.credit().compareTo(source.posting().cogsAmount()) != 0) {
                throw new IllegalArgumentException("Original shipment journal does not match its Workflow line outcome.");
            }
            verified.put(entry.getKey(), source);
        }
        return new LockedSources(verified, new AccountMappings(inventoryAccount, cogsAccount));
    }

    private List<CustomerReturnPostingLine> validateDisposition(LegalEntity entity,
            FulfillmentReturn receipt, PlannedReturn planned, List<FulfillmentStockEffect> effects,
            Map<SourceKey, CandidateSource> sources, Map<SourceKey, PriorSource> prior,
            long destinationBinId, LocalDate dispositionDate) {
        if (effects.isEmpty()) {
            throw new IllegalStateException("Fulfillment posted no public effects for an inspected return.");
        }
        Map<Integer, BigDecimal> quantities = new HashMap<>();
        Map<SourceKey, BigDecimal> currentReversals = new HashMap<>();
        List<CustomerReturnPostingLine> lines = new ArrayList<>();
        Set<String> returnMovementLines = new HashSet<>();
        for (FulfillmentStockEffect effect : effects) {
            SourceKey key = new SourceKey(effect.sourceIssueMovementId(), effect.sourceIssueMovementLineNumber());
            CandidateSource source = sources.get(key);
            PlannedLine plannedLine = planned.lines().get(effect.salesLineNumber());
            if (effect.entityId() != entity.id() || effect.returnId() == null || effect.returnId() != receipt.id()
                    || plannedLine == null || source == null || effect.shipmentId() != source.effect().shipmentId()
                    || effect.skuId() != source.effect().skuId() || !effect.currency().equals(entity.currency())
                    || !effect.movementDate().equals(dispositionDate) || effect.binId() != destinationBinId
                    || effect.type() != plannedLine.effectType() || effect.quantity().signum() <= 0
                    || effect.quantity().scale() > 6 || effect.stockQuantityChange().signum() < 0
                    || effect.stockValueChange().signum() < 0 || effect.stockValueChange().scale() > 2
                    || effect.stockValueChange().compareTo(source.posting().cogsAmount()) > 0
                    || effect.type() == StockEffectType.RETURN_RESTOCK
                    && effect.stockQuantityChange().compareTo(effect.quantity()) != 0
                    || effect.type() == StockEffectType.RETURN_SCRAP
                    && (effect.stockQuantityChange().signum() != 0 || effect.stockValueChange().signum() != 0)
                    || source.posting().status() == MovementCostPostingStatus.NO_VALUE
                    && effect.stockValueChange().signum() != 0) {
                throw new IllegalArgumentException("Fulfillment disposition effect does not match its verified source line.");
            }
            String movementKey = effect.inventoryMovementId() + ":" + effect.inventoryMovementLineNumber();
            if (!returnMovementLines.add(movementKey)) {
                throw new IllegalStateException("Fulfillment returned a duplicate physical movement line.");
            }
            quantities.merge(effect.salesLineNumber(), effect.quantity(), BigDecimal::add);
            currentReversals.merge(key, effect.stockValueChange(), BigDecimal::add);
            lines.add(new CustomerReturnPostingLine(lines.size() + 1, effect.shipmentId(),
                    effect.salesLineNumber(), effect.inventoryMovementId(), effect.inventoryMovementLineNumber(),
                    effect.sourceIssueMovementId(), effect.sourceIssueMovementLineNumber(), effect.skuId(), effect.sku(),
                    effect.unitCode(), effect.batchCode(), effect.serialCode(), effect.quantity(),
                    effect.stockQuantityChange(), effect.stockValueChange(), effect.currency(), effect.movementDate(),
                    effect.binId(), effect.type(), source.posting().status(), source.posting().journalId(),
                    source.posting().cogsAmount()));
        }
        for (PlannedLine line : planned.lines().values()) {
            BigDecimal returned = quantities.getOrDefault(line.receiptLine().salesLineNumber(), BigDecimal.ZERO);
            if (returned.compareTo(line.baseQuantity()) != 0) {
                throw new IllegalArgumentException("Fulfillment disposition quantity differs from its inspected Sales line.");
            }
        }
        for (Map.Entry<SourceKey, BigDecimal> reversal : currentReversals.entrySet()) {
            CandidateSource source = sources.get(reversal.getKey());
            PriorSource previous = prior.get(reversal.getKey());
            BigDecimal priorValue = previous == null ? ZERO : previous.restockedValue();
            if (previous != null && (previous.sourcePostingStatus() != source.posting().status()
                    || !Objects.equals(previous.sourceCogsJournalId(), source.posting().journalId())
                    || previous.sourceCogsAmount().compareTo(source.posting().cogsAmount()) != 0)) {
                throw new IllegalStateException("Current shipment source differs from its prior return evidence.");
            }
            if (priorValue.add(reversal.getValue()).compareTo(source.posting().cogsAmount()) > 0) {
                throw new IllegalArgumentException("Customer-return COGS reversal exceeds the effective source journal value.");
            }
        }
        return List.copyOf(lines);
    }


    private long postReturnJournal(Actor actor, LegalEntity entity, FulfillmentReturn receipt,
                                   LocalDate dispositionDate, BigDecimal amount, AccountMappings mappings) {
        if (mappings == null || amount.signum() <= 0) {
            throw new IllegalStateException("Positive customer-return value requires mapped Inventory and COGS accounts.");
        }
        String reference = "CR" + Long.toString(receipt.id(), 36).toUpperCase(Locale.ROOT);
        String sourceReference = Long.toString(receipt.id());
        long journalId = accounting.postBalanced(actor, entity.id(), reference, RETURN_COGS_SOURCE_TYPE,
                sourceReference, dispositionDate, "Customer return disposition " + receipt.reference(),
                List.of(new JournalLineRequest(mappings.inventory().id(), amount, ZERO, null,
                                "Restocked customer return " + receipt.reference()),
                        new JournalLineRequest(mappings.cogs().id(), ZERO, amount, null,
                                "COGS reversal " + receipt.reference())));
        JournalEntry journal = accounting.journal(actor, entity.id(), journalId);
        if (journal.entityId() != entity.id() || !reference.equals(journal.reference())
                || !RETURN_COGS_SOURCE_TYPE.equals(journal.sourceType())
                || !sourceReference.equals(journal.sourceReference()) || !dispositionDate.equals(journal.journalDate())
                || !entity.currency().equals(journal.currency()) || journal.status() != JournalStatus.POSTED
                || journal.reversalOfId() != null || journal.reversedById() != null || journal.lines().size() != 2) {
            throw new IllegalStateException("Accounting return COGS journal does not match the disposition source.");
        }
        JournalLine inventoryDebit = journal.lines().stream()
                .filter(line -> line.accountId() == mappings.inventory().id()).findFirst()
                .orElseThrow(() -> new IllegalStateException("Return journal has no mapped Inventory debit."));
        JournalLine cogsCredit = journal.lines().stream()
                .filter(line -> line.accountId() == mappings.cogs().id()).findFirst()
                .orElseThrow(() -> new IllegalStateException("Return journal has no mapped COGS credit."));
        if (inventoryDebit.debit().compareTo(amount) != 0 || inventoryDebit.credit().signum() != 0
                || cogsCredit.debit().signum() != 0 || cogsCredit.credit().compareTo(amount) != 0) {
            throw new IllegalStateException("Return journal does not equal the public restock-value sum.");
        }
        return journalId;
    }

    private void requireOpenPeriod(Actor actor, long entityId, LocalDate dispositionDate) {
        FiscalPeriod period = platform.requireOpenFiscalPeriodForPosting(actor, entityId, dispositionDate);
        if (accounting.periodCloses(actor, entityId).stream()
                .anyMatch(close -> close.fiscalPeriodId() == period.id() && close.closed())) {
            throw new IllegalArgumentException("Accounting close overlay is closed for the disposition date.");
        }
    }

    private void requireNoReturnJournal(Actor actor, long entityId, long returnId) {
        var source = accounting.sourceJournals(actor, entityId, RETURN_COGS_SOURCE_TYPE,
                Long.toString(returnId), 0, 1);
        if (source.totalJournalCount() != 0 || !source.journals().entries().isEmpty()
                || source.journals().hasNext()) {
            throw new IllegalArgumentException("An unlinked customer-return COGS journal already exists.");
        }
    }

    private AccountingAccount requireAccount(Actor actor, long entityId, AccountRole role, AccountType type) {
        AccountingAccount account = accounting.requireMappedAccount(actor, entityId, role);
        if (account.entityId() != entityId || !account.active() || account.type() != type) {
            throw new IllegalArgumentException("Mapped " + role + " account must be an active " + type + " account.");
        }
        return account;
    }

    private void persist(Actor actor, CustomerReturnPostingResult result) {
        jdbc.update("INSERT INTO workflow_customer_return_posting (entity_id, fulfillment_return_id, "
                        + "fulfillment_return_reference, sales_return_id, sales_return_reference, sales_order_id, "
                        + "sales_order_reference, destination_bin_id, disposition_date, restocked_quantity, "
                        + "scrapped_quantity, inventory_value_restored, currency, return_cogs_journal_id, "
                        + "recorded_at, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                result.entityId(), result.fulfillmentReturnId(), result.fulfillmentReturnReference(),
                result.salesReturnId(), result.salesReturnReference(), result.salesOrderId(), result.salesOrderReference(),
                result.destinationBinId(), result.dispositionDate(), result.restockedQuantity(),
                result.scrappedQuantity(), result.inventoryValueRestored(), result.currency(),
                new SqlParameterValue(java.sql.Types.BIGINT, result.returnCogsJournalId()),
                OffsetDateTime.ofInstant(result.recordedAt(), ZoneOffset.UTC), actor.id());
        for (CustomerReturnPostingLine line : result.lines()) {
            jdbc.update("INSERT INTO workflow_customer_return_posting_line (entity_id, fulfillment_return_id, "
                            + "sequence_number, shipment_id, sales_line_number, return_movement_id, "
                            + "return_movement_line_number, source_issue_movement_id, "
                            + "source_issue_movement_line_number, sku_id, sku_code, unit_code, batch_code, "
                            + "serial_code, quantity, stock_quantity_change, stock_value_change, currency, "
                            + "movement_date, bin_id, effect_type, source_posting_status, "
                            + "source_cogs_journal_id, source_cogs_amount) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    result.entityId(), result.fulfillmentReturnId(), line.sequenceNumber(), line.shipmentId(),
                    line.salesLineNumber(), line.returnMovementId(), line.returnMovementLineNumber(),
                    line.sourceIssueMovementId(), line.sourceIssueMovementLineNumber(), line.skuId(), line.skuCode(),
                    line.unitCode(), line.batchCode(), line.serialCode(), line.quantity(),
                    line.stockQuantityChange(), line.stockValueChange(), line.currency(), line.movementDate(),
                    line.binId(), line.effectType().name(), line.sourcePostingStatus().name(),
                    new SqlParameterValue(java.sql.Types.BIGINT, line.sourceCogsJournalId()), line.sourceCogsAmount());
        }
    }

    private CustomerReturnPostingResult storedResultOrNull(long entityId, long returnId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM workflow_customer_return_posting "
                + "WHERE entity_id = ? AND fulfillment_return_id = ?", Integer.class, entityId, returnId);
        return count == null || count == 0 ? null : storedResult(entityId, returnId);
    }

    private CustomerReturnPostingResult storedResult(long entityId, long returnId) {
        StoredHeader header = jdbc.query("SELECT * FROM workflow_customer_return_posting "
                        + "WHERE entity_id = ? AND fulfillment_return_id = ?", HEADER_MAPPER, entityId, returnId)
                .stream().findFirst().orElseThrow(() ->
                        new IllegalArgumentException("Workflow customer-return posting was not found."));
        List<CustomerReturnPostingLine> lines = jdbc.query(
                "SELECT * FROM workflow_customer_return_posting_line WHERE entity_id = ? "
                        + "AND fulfillment_return_id = ? ORDER BY sequence_number", LINE_MAPPER, entityId, returnId);
        return new CustomerReturnPostingResult(header.entityId(), header.fulfillmentReturnId(),
                header.fulfillmentReturnReference(), header.salesReturnId(), header.salesReturnReference(),
                header.salesOrderId(), header.salesOrderReference(), header.destinationBinId(),
                header.dispositionDate(), header.restockedQuantity(), header.scrappedQuantity(),
                header.inventoryValueRestored(), header.currency(), header.returnCogsJournalId(),
                header.recordedAt(), lines);
    }

    private static final RowMapper<StoredHeader> HEADER_MAPPER = (rs, row) -> new StoredHeader(
            rs.getLong("entity_id"), rs.getLong("fulfillment_return_id"),
            rs.getString("fulfillment_return_reference"), rs.getLong("sales_return_id"),
            rs.getString("sales_return_reference"), rs.getLong("sales_order_id"),
            rs.getString("sales_order_reference"), rs.getLong("destination_bin_id"),
            rs.getDate("disposition_date").toLocalDate(), rs.getBigDecimal("restocked_quantity"),
            rs.getBigDecimal("scrapped_quantity"), rs.getBigDecimal("inventory_value_restored"),
            rs.getString("currency"), rs.getObject("return_cogs_journal_id", Long.class),
            rs.getObject("recorded_at", OffsetDateTime.class).toInstant());

    private static final RowMapper<CustomerReturnPostingLine> LINE_MAPPER = (rs, row) ->
            new CustomerReturnPostingLine(rs.getInt("sequence_number"), rs.getLong("shipment_id"),
                    rs.getInt("sales_line_number"), rs.getLong("return_movement_id"),
                    rs.getInt("return_movement_line_number"), rs.getLong("source_issue_movement_id"),
                    rs.getInt("source_issue_movement_line_number"), rs.getLong("sku_id"),
                    rs.getString("sku_code"), rs.getString("unit_code"), rs.getString("batch_code"),
                    rs.getString("serial_code"), rs.getBigDecimal("quantity"),
                    rs.getBigDecimal("stock_quantity_change"), rs.getBigDecimal("stock_value_change"),
                    rs.getString("currency"), rs.getDate("movement_date").toLocalDate(), rs.getLong("bin_id"),
                    StockEffectType.valueOf(rs.getString("effect_type")),
                    MovementCostPostingStatus.valueOf(rs.getString("source_posting_status")),
                    rs.getObject("source_cogs_journal_id", Long.class), rs.getBigDecimal("source_cogs_amount"));


    private static void authorize(Actor actor, long entityId, long returnId, long binId, LocalDate date) {
        authorizeRead(actor, entityId, returnId);
        if (binId < 1 || date == null) {
            throw new IllegalArgumentException("Disposition bin and date are required.");
        }
    }

    private static void authorizeRead(Actor actor, long entityId, long returnId) {
        Objects.requireNonNull(actor, "actor");
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only an administrator can access Workflow customer-return postings.");
        }
        if (entityId < 1 || returnId < 1) {
            throw new IllegalArgumentException("Entity and Fulfillment return identifiers are required.");
        }
    }

    private void lockEntity(long entityId) {
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);
    }

    private static String journalReference(long returnId) {
        return "CR" + Long.toString(returnId, 36).toUpperCase(Locale.ROOT);
    }

    private record SourceKey(long movementId, int lineNumber) {}

    private record PlannedLine(FulfillmentReturnLine receiptLine, CatalogSku sku,
                               BigDecimal baseQuantity, StockEffectType effectType) {}

    private record PlannedReturn(Map<Integer, PlannedLine> lines) {}

    private record CandidateSource(FulfillmentStockEffect effect, ShipmentCostPostingRun run,
                                   MovementLineCostPosting posting) {}

    private record PriorSource(BigDecimal returnedQuantity, BigDecimal restockedValue,
                               MovementCostPostingStatus sourcePostingStatus, Long sourceCogsJournalId,
                               BigDecimal sourceCogsAmount) {}

    private record AccountMappings(AccountingAccount inventory, AccountingAccount cogs) {}

    private record LockedSources(Map<SourceKey, CandidateSource> sources, AccountMappings mappings) {}

    private record StoredHeader(long entityId, long fulfillmentReturnId, String fulfillmentReturnReference,
                                long salesReturnId, String salesReturnReference, long salesOrderId,
                                String salesOrderReference, long destinationBinId, LocalDate dispositionDate,
                                BigDecimal restockedQuantity, BigDecimal scrappedQuantity,
                                BigDecimal inventoryValueRestored, String currency, Long returnCogsJournalId,
                                Instant recordedAt) {}
}