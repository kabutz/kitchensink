// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.assets.api.Asset;
import org.kitchensink.erp.assets.api.AssetDisposalLedgerFacts;
import org.kitchensink.erp.assets.api.AssetLedgerPosting;
import org.kitchensink.erp.assets.api.AssetLedgerPostingEventType;
import org.kitchensink.erp.assets.api.AssetLedgerPostingRequest;
import org.kitchensink.erp.assets.api.AssetLedgerStatus;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.api.AssetPostingSource;
import org.kitchensink.erp.assets.api.AssetPostingSourceStatus;
import org.kitchensink.erp.assets.api.AssetPostingSourceType;
import org.kitchensink.erp.assets.api.AssetStatus;
import org.kitchensink.erp.assets.api.AssetTransfer;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.PayableInvoice;
import org.kitchensink.erp.payables.api.PayableInvoiceKind;
import org.kitchensink.erp.payables.api.PayableInvoiceLine;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayableMatchStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.receivables.api.AssetDisposalReceivable;
import org.kitchensink.erp.receivables.api.AssetDisposalReceivableStatus;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.workflow.api.AssetDisposalProceedsRequest;
import org.kitchensink.erp.workflow.api.FixedAssetChargeResult;
import org.kitchensink.erp.workflow.api.FixedAssetPostingResult;
import org.kitchensink.erp.workflow.api.FixedAssetPostingWorkflowService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Coordinates fixed-asset capitalization, charges, and confirmed disposal postings (decision #29).
 * <p>Every command locks the shared {@code legal_entity} row first. Capitalization then locks its Workflow AP-line
 * capacity row before consulting Payables and Accounting; the entity lock is also the gate shared with direct
 * {@code PayablesService.postInvoice} calls. Disposal verifies its source through Assets, creates and posts positive
 * proceeds through Receivables when needed, then posts its Accounting journal and Assets evidence, all under the same
 * entity lock. The AP-line capacity row bounds capitalization allocations only.
 */
public class FixedAssetPostingWorkflowServiceImpl implements FixedAssetPostingWorkflowService {
    static final String SOURCE_TYPE = "FA-CAPITALIZATION";
    private static final String DISPOSAL_SOURCE_TYPE = "FA-DISPOSAL";
    private static final int MAX_REASON = 240;

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final PayablesService payables;
    private final AccountingService accounting;
    private final AssetService assets;
    private final ReceivablesService receivables;
    private final Clock clock;

    /** Creates the fixed-asset posting coordinator.
     * @param jdbc shared transaction-aware JDBC access for the entity lock and Workflow-owned rows
     * @param platform entity authorization, functional currency and audit trail
     * @param payables owner of the source invoice and its single AP/tax posting
     * @param accounting sole journal writer and owner of account-role mappings
     * @param assets owner of the asset register and its ledger-posting evidence
     * @param receivables owner of disposal-proceeds invoices and their posting
     * @param clock source of the commit timestamp
     */
    public FixedAssetPostingWorkflowServiceImpl(JdbcTemplate jdbc, PlatformService platform,
                                                PayablesService payables, AccountingService accounting,
                                                AssetService assets, ReceivablesService receivables, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.platform = Objects.requireNonNull(platform);
        this.payables = Objects.requireNonNull(payables);
        this.accounting = Objects.requireNonNull(accounting);
        this.assets = Objects.requireNonNull(assets);
        this.receivables = Objects.requireNonNull(receivables);
        this.clock = Objects.requireNonNull(clock);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public FixedAssetPostingResult capitalizeApExpenseLine(Actor actor, long entityId, long assetId,
                                                           long payableInvoiceId, int invoiceLineNumber,
                                                           BigDecimal amount, LocalDate postingDate,
                                                           String reason) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(assetId, "Asset");
        requirePositive(payableInvoiceId, "Payables invoice");
        requirePositive(invoiceLineNumber, "Invoice line");
        BigDecimal exactAmount = amount(amount);
        Objects.requireNonNull(postingDate, "postingDate");
        String normalizedReason = reason(reason);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        // 1. The shared entity lock serializes this command with every Workflow and Payables writer of the entity.
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);

        FixedAssetPostingResult prior = stored("a.entity_id = ? AND a.invoice_id = ? AND a.line_number = ? "
                + "AND a.asset_id = ?", entityId, payableInvoiceId, invoiceLineNumber, assetId);
        if (prior != null) {
            if (prior.amount().compareTo(exactAmount) != 0 || !prior.postingDate().equals(postingDate)
                    || !Objects.equals(prior.reason(), normalizedReason)) {
                throw new IllegalArgumentException("This asset allocation was already capitalized with different data.");
            }
            return prior;
        }
        if (stored("a.entity_id = ? AND a.asset_id = ?", entityId, assetId) != null) {
            throw new IllegalArgumentException("The asset has already been capitalized from another source line.");
        }

        // 2. The persisted line-capacity row bounds every allocation drawn from this invoice line.
        BigDecimal allocated = lockLineCapacity(entityId, payableInvoiceId, invoiceLineNumber);
        PayableInvoice invoice = payables.invoice(actor, entityId, payableInvoiceId);
        PayableInvoiceLine line = eligibleLine(entity, invoice, invoiceLineNumber);
        boolean postInvoice = invoice.status() == PayableInvoiceStatus.APPROVED;
        if (postInvoice && !postingDate.equals(invoice.invoiceDate())) {
            throw new IllegalArgumentException("An approved invoice is posted and reclassified on its invoice date.");
        }
        if (!postInvoice) {
            if (postingDate.isBefore(invoice.invoiceDate())) {
                throw new IllegalArgumentException("Reclassification cannot precede the invoice date.");
            }
            if (normalizedReason == null) {
                throw new IllegalArgumentException("A reason is required to reclassify an already posted invoice.");
            }
        }
        Asset asset = eligibleAsset(actor, entity, assetId, exactAmount);
        if (allocated.add(exactAmount).compareTo(line.netAmount()) > 0) {
            throw new IllegalArgumentException("Allocation exceeds the remaining net amount of the invoice line ("
                    + line.netAmount().subtract(allocated).toPlainString() + " " + entity.currency() + ").");
        }
        Long costCenterId = costCenterOn(actor, entityId, asset, postingDate);
        AccountingAccount fixedAssetCost = accounting.requireMappedAccount(actor, entityId,
                AccountRole.FIXED_ASSET_COST);
        AccountingAccount expense = accounting.requireMappedAccount(actor, entityId, AccountRole.EXPENSE);

        // 3. Payables posts the approved invoice once; an already posted invoice is never posted again.
        long apJournalId;
        if (postInvoice) {
            payables.postInvoice(actor, entityId, payableInvoiceId);
            PayableInvoice posted = payables.invoice(actor, entityId, payableInvoiceId);
            if (posted.status() != PayableInvoiceStatus.POSTED || posted.journalId() == null) {
                throw new IllegalStateException("Payables did not post the source invoice.");
            }
            apJournalId = posted.journalId();
        } else {
            apJournalId = invoice.journalId();
        }

        // 4. Accounting writes the net reclassification under the stable per-asset source identity.
        long postingId = jdbc.queryForObject("SELECT NEXT VALUE FOR workflow_fa_capitalization_seq", Long.class);
        String journalReference = "FAC" + Long.toString(postingId, 36).toUpperCase(Locale.ROOT);
        String sourceReference = "AP:" + payableInvoiceId + ":LINE:" + invoiceLineNumber + ":ASSET:" + assetId;
        String memo = "Capitalize AP " + invoice.reference() + " line " + invoiceLineNumber;
        long reclassJournalId = accounting.postBalanced(actor, entityId, journalReference, SOURCE_TYPE,
                sourceReference, postingDate, "Fixed-asset capitalization of AP invoice " + invoice.reference()
                        + " line " + invoiceLineNumber + " into asset " + asset.reference(),
                List.of(new JournalLineRequest(fixedAssetCost.id(), exactAmount, BigDecimal.ZERO, costCenterId, memo),
                        new JournalLineRequest(expense.id(), BigDecimal.ZERO, exactAmount, costCenterId, memo)));

        // 5. Assets validates the posted journal against the register and records immutable evidence.
        AssetLedgerPosting evidence = assets.recordLedgerPosting(actor, entityId, assetId,
                new AssetLedgerPostingRequest(AssetLedgerPostingEventType.CAPITALIZATION, SOURCE_TYPE,
                        sourceReference, postingId, reclassJournalId));
        if (evidence.entityId() != entityId || evidence.assetId() != assetId
                || evidence.workflowPostingId() != postingId || evidence.journalId() != reclassJournalId
                || evidence.eventAmount().compareTo(exactAmount) != 0) {
            throw new IllegalStateException("Assets evidence does not match the capitalization.");
        }

        jdbc.update("UPDATE workflow_fa_line_capacity SET allocated_amount = allocated_amount + ? "
                + "WHERE entity_id = ? AND invoice_id = ? AND line_number = ?",
                exactAmount, entityId, payableInvoiceId, invoiceLineNumber);
        jdbc.update("INSERT INTO workflow_fa_capitalization (id, entity_id, asset_id, invoice_id, line_number, amount, "
                        + "currency, posting_date, reason, source_type, source_reference, ap_journal_id, "
                        + "ap_posted_by_workflow, reclass_journal_id, reclass_journal_reference, asset_evidence_id, "
                        + "recorded_by, recorded_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                postingId, entityId, assetId, payableInvoiceId, invoiceLineNumber, exactAmount, entity.currency(),
                postingDate, normalizedReason, SOURCE_TYPE, sourceReference, apJournalId, postInvoice,
                reclassJournalId, journalReference, evidence.id(), actor.id(), Timestamp.from(clock.instant()));
        platform.recordAuditEvent(actor, "Workflow capitalized " + exactAmount.toPlainString() + " "
                + entity.currency() + " from AP invoice " + invoice.reference() + " line " + invoiceLineNumber
                + " into asset " + asset.reference() + " with journal " + reclassJournalId
                + (postInvoice ? " after posting the invoice." : "."));
        return stored("a.entity_id = ? AND a.id = ?", entityId, postingId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
    public FixedAssetPostingResult posting(Actor actor, long entityId, long postingId) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(postingId, "Fixed-asset posting");
        platform.legalEntity(actor, entityId);
        FixedAssetPostingResult result = stored("a.entity_id = ? AND a.id = ?", entityId, postingId);
        if (result == null) {
            throw new IllegalArgumentException("Fixed-asset posting does not exist in the selected legal entity.");
        }
        return result;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public FixedAssetChargeResult postDepreciation(Actor actor, long entityId, long assetId,
                                                   long depreciationPreviewId) {
        return postCharge(actor, entityId, assetId, depreciationPreviewId, AssetPostingSourceType.DEPRECIATION);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public FixedAssetChargeResult postImpairment(Actor actor, long entityId, long assetId,
                                                 long impairmentPreviewId) {
        return postCharge(actor, entityId, assetId, impairmentPreviewId, AssetPostingSourceType.IMPAIRMENT);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
    public FixedAssetChargeResult charge(Actor actor, long entityId, long chargeId) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(chargeId, "Fixed-asset charge");
        platform.legalEntity(actor, entityId);
        FixedAssetChargeResult result = storedCharge("c.entity_id = ? AND c.id = ?", entityId, chargeId);
        if (result == null) {
            throw new IllegalArgumentException("Fixed-asset charge does not exist in the selected legal entity.");
        }
        return result;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public FixedAssetPostingResult postDisposal(Actor actor, long entityId, long assetId,
                                                long confirmedDisposalId) {
        return postDisposalInternal(actor, entityId, assetId, confirmedDisposalId, null);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public FixedAssetPostingResult postDisposal(Actor actor, long entityId, long assetId,
                                                long confirmedDisposalId,
                                                AssetDisposalProceedsRequest proceedsRequest) {
        return postDisposalInternal(actor, entityId, assetId, confirmedDisposalId, proceedsRequest);
    }

    private FixedAssetPostingResult postDisposalInternal(Actor actor, long entityId, long assetId,
                                                         long confirmedDisposalId,
                                                         AssetDisposalProceedsRequest proceedsRequest) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(assetId, "Asset");
        requirePositive(confirmedDisposalId, "Confirmed disposal");
        LegalEntity entity = platform.legalEntity(actor, entityId);
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);

        AssetPostingSource source = assets.postingSource(actor, entityId, assetId,
                AssetPostingSourceType.DISPOSAL, confirmedDisposalId);
        Asset asset = assets.asset(actor, entityId, assetId);
        validateDisposalSource(entity, asset, source, assetId, confirmedDisposalId);
        boolean positiveProceeds = source.proceeds().signum() > 0;
        if (positiveProceeds != (proceedsRequest != null)) {
            throw new IllegalArgumentException(positiveProceeds
                    ? "Positive disposal proceeds require a Receivables assertion request."
                    : "A zero-proceeds disposal must not include a Receivables request.");
        }

        List<AssetLedgerPosting> history = assets.ledgerPostings(actor, entityId, assetId);
        DisposalVector vector = disposalVector(entity, asset, source, history);
        List<AssetLedgerPosting> priorDisposals = history.stream()
                .filter(posting -> posting.eventType() == AssetLedgerPostingEventType.DISPOSAL).toList();
        if (priorDisposals.size() > 1) {
            throw new IllegalStateException("Assets contains multiple disposal postings for one asset.");
        }
        if (!priorDisposals.isEmpty()) {
            AssetLedgerPosting prior = priorDisposals.getFirst();
            if (!source.accountingSourceType().equals(prior.eventSourceType())
                    || !source.accountingSourceReference().equals(prior.eventSourceReference())) {
                throw new IllegalArgumentException("The asset already has disposal evidence for another source.");
            }
            return replayDisposal(actor, entity, asset, source, vector, prior, confirmedDisposalId, proceedsRequest);
        }

        List<JournalLineRequest> journalLines = disposalJournalLines(actor, entity, source, vector);
        AssetDisposalReceivable receivable = positiveProceeds
                ? createAndPostDisposalReceivable(actor, entity, source, confirmedDisposalId, proceedsRequest)
                : null;
        Long receivableId = receivable == null ? null : receivable.invoiceId();
        AssetDisposalLedgerFacts facts = vector.ledgerFacts(receivableId);

        long postingId = jdbc.queryForObject("SELECT NEXT VALUE FOR workflow_fa_charge_seq", Long.class);
        String journalReference = "FAD" + Long.toString(postingId, 36).toUpperCase(Locale.ROOT);
        long journalId = accounting.postBalanced(actor, entityId, journalReference,
                source.accountingSourceType(), source.accountingSourceReference(), source.effectiveOn(),
                "Fixed-asset disposal of asset " + assetId + " from confirmed event " + confirmedDisposalId,
                journalLines);
        JournalEntry journal = verifyDisposalJournal(actor, entity, source, journalId);

        AssetLedgerPosting evidence = assets.recordLedgerPosting(actor, entityId, assetId,
                new AssetLedgerPostingRequest(AssetLedgerPostingEventType.DISPOSAL,
                        source.accountingSourceType(), source.accountingSourceReference(), postingId, journalId,
                        receivableId));
        if (!matchesDisposalEvidence(evidence, entity, asset, source, vector, facts, postingId, journalId)) {
            throw new IllegalStateException("Assets evidence does not match the confirmed disposal.");
        }
        platform.recordAuditEvent(actor, "Workflow posted disposal of asset " + assetId + " for net book value "
                + vector.netBookValue().toPlainString() + " " + entity.currency() + " with journal " + journalId
                + (receivable == null ? "." : " and Receivables invoice " + receivable.invoiceId() + "."));
        return disposalResult(evidence, journal, receivable);
    }

    private FixedAssetPostingResult replayDisposal(Actor actor, LegalEntity entity, Asset asset,
                                                   AssetPostingSource source,
                                                   DisposalVector vector, AssetLedgerPosting prior,
                                                   long confirmedDisposalId,
                                                   AssetDisposalProceedsRequest proceedsRequest) {
        AssetDisposalLedgerFacts priorFacts = prior.disposalFacts();
        Long receivableId = priorFacts == null ? null : priorFacts.proceedsReceivableId();
        if (vector.proceeds().signum() > 0 && (receivableId == null || receivableId <= 0)
                || vector.proceeds().signum() == 0 && receivableId != null) {
            throw new IllegalStateException("Stored disposal evidence has an invalid Receivables identity.");
        }
        AssetDisposalLedgerFacts expectedFacts = vector.ledgerFacts(receivableId);
        if (!matchesDisposalEvidence(prior, entity, asset, source, vector, expectedFacts,
                prior.workflowPostingId(), prior.journalId())) {
            throw new IllegalArgumentException("The confirmed disposal was already posted with different data.");
        }

        AssetDisposalReceivable receivable = null;
        if (receivableId == null) {
            if (proceedsRequest != null) {
                throw new IllegalArgumentException("A zero-proceeds disposal must not include a Receivables request.");
            }
        } else {
            receivable = receivables.assetDisposalReceivableForDisposal(actor, entity.id(), confirmedDisposalId);
            if (receivable.invoiceId() != receivableId) {
                throw new IllegalStateException("Assets disposal evidence identifies a different Receivables invoice.");
            }
            verifyDisposalReceivable(entity, source, confirmedDisposalId, proceedsRequest, receivable, true);
        }
        JournalEntry journal = verifyDisposalJournal(actor, entity, source, prior.journalId());
        return disposalResult(prior, journal, receivable);
    }

    private AssetDisposalReceivable createAndPostDisposalReceivable(Actor actor, LegalEntity entity,
                                                                    AssetPostingSource source,
                                                                    long confirmedDisposalId,
                                                                    AssetDisposalProceedsRequest request) {
        String reference = disposalReceivableReference(entity.id(), confirmedDisposalId);
        String sourceKey = disposalReceivableSourceKey(entity.id(), confirmedDisposalId);
        long invoiceId = receivables.createAssetDisposalReceivable(actor, entity.id(), reference, sourceKey,
                confirmedDisposalId, request.buyerObligationReference(), request.crmAccountId(), source.proceeds(),
                source.currency(), source.effectiveOn(), request.taxCategoryCode());
        AssetDisposalReceivable draft = receivables.assetDisposalReceivableForDisposal(actor, entity.id(),
                confirmedDisposalId);
        if (draft.invoiceId() != invoiceId) {
            throw new IllegalStateException("Receivables returned a different invoice for the confirmed disposal.");
        }
        verifyDisposalReceivable(entity, source, confirmedDisposalId, request, draft, false);
        if (draft.status() != AssetDisposalReceivableStatus.DRAFT) {
            throw new IllegalStateException("A disposal receivable without matching Assets evidence must be a draft.");
        }

        receivables.postAssetDisposalReceivable(actor, entity.id(), invoiceId);
        AssetDisposalReceivable posted = receivables.assetDisposalReceivableForDisposal(actor, entity.id(),
                confirmedDisposalId);
        verifyDisposalReceivable(entity, source, confirmedDisposalId, request, posted, true);
        if (posted.invoiceId() != invoiceId || posted.status() != AssetDisposalReceivableStatus.POSTED) {
            throw new IllegalStateException("Receivables did not post the confirmed disposal invoice.");
        }
        return posted;
    }

    private void verifyDisposalReceivable(LegalEntity entity, AssetPostingSource source, long confirmedDisposalId,
                                          AssetDisposalProceedsRequest request, AssetDisposalReceivable receivable,
                                          boolean posted) {
        if (request == null || receivable == null || receivable.invoiceId() <= 0
                || receivable.entityId() != entity.id() || receivable.confirmedDisposalId() != confirmedDisposalId
                || !disposalReceivableReference(entity.id(), confirmedDisposalId).equals(receivable.reference())
                || !disposalReceivableSourceKey(entity.id(), confirmedDisposalId).equals(receivable.sourceKey())
                || receivable.crmAccountId() != request.crmAccountId()
                || !request.buyerObligationReference().equals(receivable.buyerObligationReference())
                || !request.taxCategoryCode().equals(receivable.taxCategory())
                || !entity.currency().equals(receivable.currency())
                || !source.effectiveOn().equals(receivable.effectiveDate())
                || !sameAmount(source.proceeds(), receivable.netProceeds())) {
            throw new IllegalArgumentException("Receivables evidence does not match the confirmed disposal request.");
        }
        if (posted) {
            if (receivable.status() != AssetDisposalReceivableStatus.POSTED
                    && receivable.status() != AssetDisposalReceivableStatus.PARTIALLY_SETTLED
                    && receivable.status() != AssetDisposalReceivableStatus.SETTLED) {
                throw new IllegalStateException("Disposal proceeds require a posted Receivables invoice.");
            }
            if (receivable.journalId() == null || receivable.journalId() <= 0) {
                throw new IllegalStateException("Posted disposal proceeds have no Receivables journal.");
            }
        } else if (receivable.status() != AssetDisposalReceivableStatus.DRAFT || receivable.journalId() != null) {
            throw new IllegalStateException("A new disposal receivable must remain draft until Workflow posts it.");
        }
    }


    private List<JournalLineRequest> disposalJournalLines(Actor actor, LegalEntity entity, AssetPostingSource source,
                                                          DisposalVector vector) {
        List<JournalLineRequest> lines = new ArrayList<>();
        Set<Long> accountIds = new HashSet<>();
        String memo = "Asset disposal " + source.accountingSourceReference();
        addDisposalJournalLine(actor, entity, AccountRole.ACCUMULATED_DEPRECIATION,
                vector.accumulatedDepreciation(), true, source.costCenterId(), memo, accountIds, lines);
        addDisposalJournalLine(actor, entity, AccountRole.ACCUMULATED_IMPAIRMENT,
                vector.accumulatedImpairment(), true, source.costCenterId(), memo, accountIds, lines);
        addDisposalJournalLine(actor, entity, AccountRole.ASSET_DISPOSAL_CLEARING,
                vector.proceeds(), true, source.costCenterId(), memo, accountIds, lines);
        addDisposalJournalLine(actor, entity, AccountRole.ASSET_DISPOSAL_LOSS,
                vector.loss(), true, source.costCenterId(), memo, accountIds, lines);
        addDisposalJournalLine(actor, entity, AccountRole.FIXED_ASSET_COST,
                vector.costAmount(), false, source.costCenterId(), memo, accountIds, lines);
        addDisposalJournalLine(actor, entity, AccountRole.ASSET_DISPOSAL_GAIN,
                vector.gain(), false, source.costCenterId(), memo, accountIds, lines);
        return List.copyOf(lines);
    }

    private void addDisposalJournalLine(Actor actor, LegalEntity entity, AccountRole role, BigDecimal amount,
                                        boolean debit, Long costCenterId, String memo, Set<Long> accountIds,
                                        List<JournalLineRequest> lines) {
        if (amount.signum() == 0) {
            return;
        }
        AccountingAccount account = accounting.requireMappedAccount(actor, entity.id(), role);
        if (account.entityId() != entity.id() || !accountIds.add(account.id())) {
            throw new IllegalStateException("Disposal journal roles require distinct active same-entity accounts.");
        }
        lines.add(new JournalLineRequest(account.id(), debit ? amount : BigDecimal.ZERO,
                debit ? BigDecimal.ZERO : amount, costCenterId, memo));
    }

    private JournalEntry verifyDisposalJournal(Actor actor, LegalEntity entity, AssetPostingSource source,
                                               long journalId) {
        JournalEntry journal = accounting.journal(actor, entity.id(), journalId);
        BigDecimal debits = journal.lines().stream().map(line -> line.debit()).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credits = journal.lines().stream().map(line -> line.credit()).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (journal.id() != journalId || journal.entityId() != entity.id() || journal.status() != JournalStatus.POSTED
                || !entity.currency().equals(journal.currency()) || !source.effectiveOn().equals(journal.journalDate())
                || !source.accountingSourceType().equals(journal.sourceType())
                || !source.accountingSourceReference().equals(journal.sourceReference())
                || journal.reference() == null || journal.reference().isBlank() || journal.lines().isEmpty()
                || debits.compareTo(credits) != 0) {
            throw new IllegalStateException("Accounting journal does not match the confirmed disposal.");
        }
        return journal;
    }

    private boolean matchesDisposalEvidence(AssetLedgerPosting evidence, LegalEntity entity, Asset asset,
                                            AssetPostingSource source, DisposalVector vector,
                                            AssetDisposalLedgerFacts facts, long postingId, long journalId) {
        return evidence != null && evidence.entityId() == entity.id() && evidence.assetId() == asset.id()
                && evidence.eventType() == AssetLedgerPostingEventType.DISPOSAL
                && DISPOSAL_SOURCE_TYPE.equals(evidence.eventSourceType())
                && source.accountingSourceReference().equals(evidence.eventSourceReference())
                && evidence.workflowPostingId() == postingId && evidence.journalId() == journalId
                && sameAmount(evidence.eventAmount(), vector.netBookValue())
                && entity.currency().equals(evidence.currency())
                && source.effectiveOn().equals(evidence.effectiveOn())
                && source.accountingSourceType().equals(evidence.accountingSourceType())
                && source.accountingSourceReference().equals(evidence.accountingSourceReference())
                && vector.matches(evidence.disposalFacts(), facts.proceedsReceivableId());
    }

    private static FixedAssetPostingResult disposalResult(AssetLedgerPosting evidence, JournalEntry journal,
                                                           AssetDisposalReceivable receivable) {
        return new FixedAssetPostingResult(evidence.workflowPostingId(), evidence.entityId(), evidence.assetId(),
                receivable == null ? 0 : receivable.invoiceId(), 0, evidence.eventAmount(), evidence.currency(),
                evidence.effectiveOn(), receivable == null ? null : receivable.buyerObligationReference(),
                evidence.accountingSourceType(), evidence.accountingSourceReference(),
                receivable == null ? 0 : receivable.journalId(), receivable != null, evidence.journalId(),
                journal.reference(), evidence.id(), evidence.recordedBy(), evidence.recordedAt());
    }

    private DisposalVector disposalVector(LegalEntity entity, Asset asset, AssetPostingSource source,
                                          List<AssetLedgerPosting> history) {
        BigDecimal depreciation = new BigDecimal("0.00");
        BigDecimal impairment = new BigDecimal("0.00");
        for (AssetLedgerPosting posting : history) {
            if (posting.eventType() != AssetLedgerPostingEventType.DEPRECIATION
                    && posting.eventType() != AssetLedgerPostingEventType.IMPAIRMENT) {
                continue;
            }
            if (posting.effectiveOn() == null) {
                throw new IllegalStateException("Asset contra evidence has no effective date.");
            }
            if (posting.effectiveOn().isAfter(source.effectiveOn())) {
                continue;
            }
            String expectedSourceType = posting.eventType() == AssetLedgerPostingEventType.DEPRECIATION
                    ? "FA-DEPRECIATION" : "FA-IMPAIRMENT";
            if (posting.entityId() != entity.id() || posting.assetId() != asset.id()
                    || posting.eventAmount() == null || posting.eventAmount().signum() <= 0
                    || !entity.currency().equals(posting.currency())
                    || !expectedSourceType.equals(posting.eventSourceType())
                    || !expectedSourceType.equals(posting.accountingSourceType())
                    || !posting.eventSourceReference().equals(posting.accountingSourceReference())) {
                throw new IllegalStateException("Asset contra evidence is inconsistent with its owner or source.");
            }
            if (posting.eventType() == AssetLedgerPostingEventType.DEPRECIATION) {
                depreciation = depreciation.add(posting.eventAmount());
            } else {
                impairment = impairment.add(posting.eventAmount());
            }
        }
        BigDecimal cost = asset.costAmount();
        BigDecimal netBookValue = cost.subtract(depreciation).subtract(impairment);
        BigDecimal difference = source.proceeds().subtract(netBookValue);
        if (cost.signum() <= 0 || depreciation.signum() < 0 || impairment.signum() < 0
                || netBookValue.signum() < 0 || !sameAmount(source.carryingValue(), netBookValue)
                || !sameAmount(source.estimatedGainLoss(), difference)) {
            throw new IllegalStateException("Confirmed disposal facts do not match posted asset evidence.");
        }
        BigDecimal gain = difference.signum() > 0 ? difference : new BigDecimal("0.00");
        BigDecimal loss = difference.signum() < 0 ? difference.negate() : new BigDecimal("0.00");
        return new DisposalVector(cost, depreciation, impairment, source.proceeds(), gain, loss, netBookValue);
    }

    private static void validateDisposalSource(LegalEntity entity, Asset asset, AssetPostingSource source,
                                               long assetId, long confirmedDisposalId) {
        String expectedReference = "ASSET:" + assetId + ":DISPOSAL:" + confirmedDisposalId;
        if (source == null || asset.entityId() != entity.id() || asset.id() != assetId
                || asset.status() != AssetStatus.DISPOSED
                || (asset.ledgerStatus() != AssetLedgerStatus.POSTED
                    && asset.ledgerStatus() != AssetLedgerStatus.DISPOSAL_POSTED)
                || !entity.currency().equals(asset.currency()) || !entity.currency().equals(source.currency())
                || source.entityId() != entity.id()
                || source.assetId() != assetId || source.eventType() != AssetPostingSourceType.DISPOSAL
                || source.eventId() != confirmedDisposalId
                || source.status() != AssetPostingSourceStatus.CONFIRMED_NOT_POSTED
                || !DISPOSAL_SOURCE_TYPE.equals(source.accountingSourceType())
                || !expectedReference.equals(source.accountingSourceReference())
                || source.effectiveOn() == null || !source.effectiveOn().equals(asset.disposedOn())
                || source.carryingValue() == null || source.proceeds() == null || source.proceeds().signum() < 0
                || source.estimatedGainLoss() == null || asset.disposalProceeds() == null
                || !sameAmount(source.proceeds(), asset.disposalProceeds())) {
            throw new IllegalArgumentException("Confirmed disposal source does not match the selected entity and asset.");
        }
    }

    private static String disposalReceivableReference(long entityId, long confirmedDisposalId) {
        return "D" + entityId + "-" + confirmedDisposalId;
    }

    private static String disposalReceivableSourceKey(long entityId, long confirmedDisposalId) {
        return "AD-" + entityId + "-" + confirmedDisposalId;
    }

    private static boolean sameAmount(BigDecimal first, BigDecimal second) {
        return first != null && second != null && first.compareTo(second) == 0;
    }

    private record DisposalVector(BigDecimal costAmount, BigDecimal accumulatedDepreciation,
                                  BigDecimal accumulatedImpairment, BigDecimal proceeds, BigDecimal gain,
                                  BigDecimal loss, BigDecimal netBookValue) {
        private AssetDisposalLedgerFacts ledgerFacts(Long receivableId) {
            if ((proceeds.signum() > 0 && (receivableId == null || receivableId <= 0))
                    || (proceeds.signum() == 0 && receivableId != null)) {
                throw new IllegalArgumentException("Positive proceeds require a Receivables ID; zero proceeds require none.");
            }
            return new AssetDisposalLedgerFacts(costAmount, accumulatedDepreciation, accumulatedImpairment,
                    proceeds, gain, loss, receivableId);
        }

        private boolean matches(AssetDisposalLedgerFacts facts, Long receivableId) {
            return facts != null && sameAmount(costAmount, facts.costAmount())
                    && sameAmount(accumulatedDepreciation, facts.accumulatedDepreciation())
                    && sameAmount(accumulatedImpairment, facts.accumulatedImpairment())
                    && sameAmount(proceeds, facts.proceeds()) && sameAmount(gain, facts.gain())
                    && sameAmount(loss, facts.loss()) && Objects.equals(receivableId, facts.proceedsReceivableId());
        }
    }

    /**
     * Posts an approved depreciation or impairment preview. Lock order: the shared {@code legal_entity} row (the same
     * first lock as capitalization), then inside the owners Accounting and the Assets row lock. The preview amount and
     * date come from {@code AssetService.postingSource} and are never recalculated.
     */
    private FixedAssetChargeResult postCharge(Actor actor, long entityId, long assetId, long previewId,
                                              AssetPostingSourceType type) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(assetId, "Asset");
        requirePositive(previewId, "Preview");
        LegalEntity entity = platform.legalEntity(actor, entityId);
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);

        FixedAssetChargeResult prior = storedCharge("c.entity_id = ? AND c.event_type = ? AND c.preview_id = ?",
                entityId, type.name(), previewId);
        if (prior != null) {
            if (prior.assetId() != assetId) {
                throw new IllegalArgumentException("The preview was already posted for a different asset.");
            }
            return prior;
        }
        AssetPostingSource source = assets.postingSource(actor, entityId, assetId, type, previewId);
        if (source.entityId() != entityId || source.assetId() != assetId || source.eventId() != previewId
                || source.status() != AssetPostingSourceStatus.APPROVED_PREVIEW) {
            throw new IllegalArgumentException("The approved preview does not match the selected entity and asset.");
        }
        if (!entity.currency().equals(source.currency())) {
            throw new IllegalArgumentException("Asset currency must equal the entity functional currency.");
        }
        BigDecimal amount = source.amount();
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("The approved preview has no positive charge to post.");
        }
        if (storedCharge("c.entity_id = ? AND c.source_type = ? AND c.source_reference = ?", entityId,
                source.accountingSourceType(), source.accountingSourceReference()) != null) {
            throw new IllegalArgumentException("A different approved preview was already posted for "
                    + source.accountingSourceReference() + ".");
        }
        boolean depreciation = type == AssetPostingSourceType.DEPRECIATION;
        AccountingAccount expense = accounting.requireMappedAccount(actor, entityId,
                depreciation ? AccountRole.DEPRECIATION_EXPENSE : AccountRole.IMPAIRMENT_LOSS);
        AccountingAccount contra = accounting.requireMappedAccount(actor, entityId,
                depreciation ? AccountRole.ACCUMULATED_DEPRECIATION : AccountRole.ACCUMULATED_IMPAIRMENT);

        long chargeId = jdbc.queryForObject("SELECT NEXT VALUE FOR workflow_fa_charge_seq", Long.class);
        String journalReference = (depreciation ? "FAD" : "FAI") + Long.toString(chargeId, 36).toUpperCase(Locale.ROOT);
        String label = depreciation ? "depreciation" : "impairment";
        String memo = "Asset " + source.acquisitionReference() + " " + label + " " + source.accountingSourceReference();
        long journalId = accounting.postBalanced(actor, entityId, journalReference, source.accountingSourceType(),
                source.accountingSourceReference(), source.effectiveOn(), "Fixed-asset " + label + " for asset "
                        + assetId + " from approved preview " + previewId,
                List.of(new JournalLineRequest(expense.id(), amount, BigDecimal.ZERO, source.costCenterId(), memo),
                        new JournalLineRequest(contra.id(), BigDecimal.ZERO, amount, source.costCenterId(), memo)));

        AssetLedgerPosting evidence = assets.recordLedgerPosting(actor, entityId, assetId,
                new AssetLedgerPostingRequest(AssetLedgerPostingEventType.valueOf(type.name()),
                        source.accountingSourceType(), source.accountingSourceReference(), chargeId, journalId));
        if (evidence.entityId() != entityId || evidence.assetId() != assetId
                || evidence.workflowPostingId() != chargeId || evidence.journalId() != journalId
                || evidence.eventAmount().compareTo(amount) != 0) {
            throw new IllegalStateException("Assets evidence does not match the " + label + " charge.");
        }
        jdbc.update("INSERT INTO workflow_fa_charge (id, entity_id, asset_id, event_type, preview_id, amount, currency, "
                        + "posting_date, source_type, source_reference, journal_id, journal_reference, "
                        + "asset_evidence_id, recorded_by, recorded_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                chargeId, entityId, assetId, type.name(), previewId, amount, entity.currency(), source.effectiveOn(),
                source.accountingSourceType(), source.accountingSourceReference(), journalId, journalReference,
                evidence.id(), actor.id(), Timestamp.from(clock.instant()));
        platform.recordAuditEvent(actor, "Workflow posted " + label + " of " + amount.toPlainString() + " "
                + entity.currency() + " for asset " + source.acquisitionReference() + " from approved preview "
                + previewId + " with journal " + journalId + ".");
        return storedCharge("c.entity_id = ? AND c.id = ?", entityId, chargeId);
    }

    private FixedAssetChargeResult storedCharge(String where, Object... args) {
        return jdbc.query("SELECT * FROM workflow_fa_charge c WHERE " + where, CHARGE_ROW, args).stream()
                .findFirst().orElse(null);
    }

    private static final RowMapper<FixedAssetChargeResult> CHARGE_ROW = (rs, row) -> new FixedAssetChargeResult(
            rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("asset_id"), rs.getString("event_type"),
            rs.getLong("preview_id"), rs.getBigDecimal("amount"), rs.getString("currency"),
            rs.getObject("posting_date", LocalDate.class), rs.getString("source_type"),
            rs.getString("source_reference"), rs.getLong("journal_id"), rs.getString("journal_reference"),
            rs.getLong("asset_evidence_id"), rs.getString("recorded_by"), rs.getTimestamp("recorded_at").toInstant());

    private BigDecimal lockLineCapacity(long entityId, long invoiceId, int lineNumber) {
        String select = "SELECT allocated_amount FROM workflow_fa_line_capacity "
                + "WHERE entity_id = ? AND invoice_id = ? AND line_number = ? FOR UPDATE";
        List<BigDecimal> rows = jdbc.queryForList(select, BigDecimal.class, entityId, invoiceId, lineNumber);
        if (rows.isEmpty()) {
            jdbc.update("INSERT INTO workflow_fa_line_capacity (entity_id, invoice_id, line_number, allocated_amount) "
                    + "VALUES (?, ?, ?, 0)", entityId, invoiceId, lineNumber);
            rows = jdbc.queryForList(select, BigDecimal.class, entityId, invoiceId, lineNumber);
        }
        return rows.getFirst();
    }

    private PayableInvoiceLine eligibleLine(LegalEntity entity, PayableInvoice invoice, int lineNumber) {
        if (invoice.entityId() != entity.id()) {
            throw new IllegalArgumentException("Payables invoice does not belong to the selected legal entity.");
        }
        if (invoice.invoiceKind() != PayableInvoiceKind.EXPENSE) {
            throw new IllegalArgumentException("Only non-PO EXPENSE invoices can be capitalized; PO invoices clear "
                    + "receipt accrual, not expense.");
        }
        boolean approved = invoice.status() == PayableInvoiceStatus.APPROVED
                && invoice.matchStatus() == PayableMatchStatus.MATCHED;
        boolean posted = invoice.status() == PayableInvoiceStatus.POSTED && invoice.journalId() != null;
        if (!approved && !posted) {
            throw new IllegalArgumentException("The invoice must be approved and matched, or already posted.");
        }
        if (invoice.disputed()) {
            throw new IllegalArgumentException("A disputed invoice cannot be capitalized.");
        }
        if (!entity.currency().equals(invoice.currency())) {
            throw new IllegalArgumentException("Invoice currency must equal the entity functional currency.");
        }
        PayableInvoiceLine line = invoice.lines().stream().filter(candidate -> candidate.lineNumber() == lineNumber)
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Invoice line does not exist."));
        if (line.creditedQuantity() != null && line.creditedQuantity().signum() != 0) {
            throw new IllegalArgumentException("An invoice line with a posted supplier credit is not eligible.");
        }
        if (line.netAmount() == null || line.netAmount().signum() <= 0) {
            throw new IllegalArgumentException("The invoice line has no positive net amount.");
        }
        return line;
    }

    private Asset eligibleAsset(Actor actor, LegalEntity entity, long assetId, BigDecimal amount) {
        Asset asset = assets.asset(actor, entity.id(), assetId);
        if (asset.entityId() != entity.id()) {
            throw new IllegalArgumentException("Asset does not belong to the selected legal entity.");
        }
        if (asset.status() == AssetStatus.DISPOSED) {
            throw new IllegalArgumentException("A disposed asset cannot be capitalized.");
        }
        if (!entity.currency().equals(asset.currency())) {
            throw new IllegalArgumentException("Asset currency must equal the entity functional currency.");
        }
        if (asset.costAmount().compareTo(amount) != 0) {
            throw new IllegalArgumentException("The allocation must equal the asset's registered cost ("
                    + asset.costAmount().toPlainString() + ").");
        }
        return asset;
    }

    /** Resolves the asset's cost center on a date from its registered assignment and transfer history. */
    private Long costCenterOn(Actor actor, long entityId, Asset asset, LocalDate date) {
        List<AssetTransfer> history = assets.transfers(actor, entityId, asset.id()).stream()
                .sorted(Comparator.comparing(AssetTransfer::transferredOn).thenComparingLong(AssetTransfer::id))
                .toList();
        Long current = history.isEmpty() ? asset.costCenterId() : history.getFirst().fromCostCenterId();
        Long onDate = current;
        for (AssetTransfer transfer : history) {
            if (!Objects.equals(current, transfer.fromCostCenterId())) {
                throw new IllegalStateException("Asset transfer history cannot establish the cost-center assignment.");
            }
            current = transfer.toCostCenterId();
            if (!transfer.transferredOn().isAfter(date)) {
                onDate = current;
            }
        }
        if (!Objects.equals(current, asset.costCenterId())) {
            throw new IllegalStateException("Asset transfer history does not match the current cost-center assignment.");
        }
        return onDate;
    }

    private FixedAssetPostingResult stored(String where, Object... args) {
        return jdbc.query("SELECT * FROM workflow_fa_capitalization a WHERE " + where, ROW, args).stream()
                .findFirst().orElse(null);
    }

    private static final RowMapper<FixedAssetPostingResult> ROW = (rs, row) -> new FixedAssetPostingResult(
            rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("asset_id"), rs.getLong("invoice_id"),
            rs.getInt("line_number"), rs.getBigDecimal("amount"), rs.getString("currency"),
            rs.getObject("posting_date", LocalDate.class), rs.getString("reason"), rs.getString("source_type"),
            rs.getString("source_reference"), rs.getLong("ap_journal_id"), rs.getBoolean("ap_posted_by_workflow"),
            rs.getLong("reclass_journal_id"), rs.getString("reclass_journal_reference"),
            rs.getLong("asset_evidence_id"), rs.getString("recorded_by"),
            rs.getTimestamp("recorded_at").toInstant());

    private static BigDecimal amount(BigDecimal amount) {
        Objects.requireNonNull(amount, "amount");
        if (amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("The allocation must be a positive amount in exact cents.");
        }
        return amount.setScale(2);
    }

    private static String reason(String reason) {
        if (reason == null || reason.isBlank()) {
            return null;
        }
        String trimmed = reason.strip();
        if (trimmed.length() > MAX_REASON) {
            throw new IllegalArgumentException("The reason must be at most " + MAX_REASON + " characters.");
        }
        return trimmed;
    }

    private static void requireAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Fixed-asset posting requires an administrator.");
        }
    }

    private static void requirePositive(long value, String label) {
        if (value <= 0) {
            throw new IllegalArgumentException(label + " ID must be positive.");
        }
    }
}
