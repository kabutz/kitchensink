// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLine;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.manufacturing.api.CostKind;
import org.kitchensink.erp.manufacturing.api.OutputDisposition;
import org.kitchensink.erp.manufacturing.api.OutputReport;
import org.kitchensink.erp.manufacturing.api.OutputReportLine;
import org.kitchensink.erp.manufacturing.api.OutputValueAvailability;
import org.kitchensink.erp.manufacturing.api.ProductionCostAllocation;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Posts source-linked production costs and report dispositions to Accounting in their owner's transaction. */
public final class JdbcProductionWipAccountingPostingService {
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final String MATERIAL = "MFG-WIP-MATERIAL";
    private static final String LABOR = "MFG-WIP-LABOR";
    private static final String OVERHEAD = "MFG-WIP-OVERHEAD";
    private static final String OUTPUT = "MFG-WIP-OUTPUT";

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final AccountingService accounting;

    /** Creates the Workflow-owned WIP journal coordinator.
     * @param jdbc transaction-aware access to immutable Workflow posting evidence
     * @param platform entity authorization and the Platform fiscal-period guard
     * @param accounting sole owner of account mappings and journal postings
     */
    public JdbcProductionWipAccountingPostingService(JdbcTemplate jdbc, PlatformService platform,
                                                       AccountingService accounting) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.platform = Objects.requireNonNull(platform);
        this.accounting = Objects.requireNonNull(accounting);
    }

    /** Posts one Inventory issue movement as a WIP debit and an Inventory credit, or records a zero-cent result.
     * @param actor administrator performing the issue
     * @param entityId owning entity
     * @param workOrderId owning work order
     * @param productionRunId immutable parent run
     * @param movement posted Inventory movement with authoritative FIFO costs
     * @return the existing or newly posted journal ID, or {@code null} for a durable no-journal event
     */
    Long postMaterialMovement(Actor actor, long entityId, long workOrderId, long productionRunId,
                              InventoryMovement movement) {
        requireTransaction();
        Objects.requireNonNull(movement, "movement");
        if (movement.id() < 1 || movement.entityId() != entityId || !"POSTED".equals(movement.status())
                || movement.lines().isEmpty()) {
            throw new IllegalStateException("Workflow requires a posted Inventory movement with source lines.");
        }
        BigDecimal amount = money(movement.lines().stream().map(line -> line.extendedCost())
                .reduce(ZERO, BigDecimal::add), "Inventory movement cost");
        String sourceReference = "MOVEMENT:" + movement.id();
        String payloadHash = fingerprint(entityId, workOrderId, productionRunId, movement.id(),
                movement.reference(), movement.sourceType(), movement.sourceReference(), movement.movementDate(),
                amount, movement.lines());
        PostingRequest request = new PostingRequest(entityId, workOrderId, productionRunId, null, null,
                null, movement.id(), MATERIAL, sourceReference, movement.movementDate(), amount, payloadHash,
                journalReference("M", movement.id()), "Production material issue " + movement.id(),
                List.of(AccountRole.WORK_IN_PROGRESS, AccountRole.INVENTORY), null, true, false);
        return post(actor, request, accounts -> List.of(
                line(accounts.get(AccountRole.WORK_IN_PROGRESS), amount, ZERO,
                        "Material issue movement " + movement.id()),
                line(accounts.get(AccountRole.INVENTORY), ZERO, amount,
                        "Material issue movement " + movement.id())));
    }

    /** Posts each immutable labor and overhead allocation consumed by an accepted report exactly once.
     * @param actor administrator recording the report
     * @param report immutable accepted output report
     * @param allocations Manufacturing's persisted allocations after the report consumption mark
     */
    void postOperationAllocations(Actor actor, OutputReport report, List<ProductionCostAllocation> allocations) {
        requireTransaction();
        Objects.requireNonNull(report, "report");
        Objects.requireNonNull(allocations, "allocations");
        if (allocations.size() != report.operationAllocationIds().size()) {
            throw new IllegalStateException("Workflow requires every report-linked operation allocation.");
        }
        String entityCurrency = platform.legalEntity(actor, report.entityId()).currency();
        String workflowReference = "OUTPUT-REPORT-" + report.id();
        for (int index = 0; index < allocations.size(); index++) {
            ProductionCostAllocation allocation = allocations.get(index);
            if (allocation.allocationId() != report.operationAllocationIds().get(index)
                    || allocation.entityId() != report.entityId() || allocation.workOrderId() != report.workOrderId()
                    || allocation.reversed() || !allocation.workflowReference().equals(java.util.Optional.of(
                            workflowReference)) || allocation.postedAt().isEmpty()
                    || !allocation.currency().equals(entityCurrency)) {
                throw new IllegalStateException("Workflow received an operation allocation not consumed by this report.");
            }
            AccountRole expenseRole = allocation.kind() == CostKind.LABOR
                    ? AccountRole.PAYROLL_EXPENSE : AccountRole.EXPENSE;
            String sourceType = allocation.kind() == CostKind.LABOR ? LABOR : OVERHEAD;
            String sourcePrefix = allocation.kind() == CostKind.LABOR
                    ? "LABOR-ALLOCATION:" : "OVERHEAD-ALLOCATION:";
            BigDecimal amount = money(allocation.amount(), "Operation cost allocation");
            String sourceReference = sourcePrefix + allocation.allocationId();
            String payloadHash = fingerprint(report.entityId(), report.workOrderId(), report.id(),
                    report.businessDate(), allocation.allocationId(), allocation.confirmationId(),
                    allocation.operationSequence(), allocation.kind(), allocation.currency(), amount);
            PostingRequest request = new PostingRequest(report.entityId(), report.workOrderId(), null,
                    allocation.confirmationId(), allocation.allocationId(), report.id(), null,
                    sourceType, sourceReference, report.businessDate(), amount, payloadHash,
                    journalReference(allocation.kind() == CostKind.LABOR ? "L" : "H", allocation.allocationId()),
                    "Production " + allocation.kind().name().toLowerCase(java.util.Locale.ROOT)
                            + " allocation " + allocation.allocationId(),
                    List.of(AccountRole.WORK_IN_PROGRESS, expenseRole), expenseRole, false, false);
            post(actor, request, accounts -> List.of(
                    line(accounts.get(AccountRole.WORK_IN_PROGRESS), amount, ZERO,
                            "Output report " + report.id() + " allocation " + allocation.allocationId()),
                    line(accounts.get(expenseRole), ZERO, amount,
                            "Output report " + report.id() + " allocation " + allocation.allocationId())));
        }
    }

    /** Posts accepted good and scrap source value, retaining rework and residual cost in WIP.
     * @param actor administrator recording the report
     * @param report immutable accepted output report and source-cost evidence
     * @return the existing or newly posted journal ID, or {@code null} for a durable no-journal event
     */
    Long postOutputReport(Actor actor, OutputReport report) {
        requireTransaction();
        Objects.requireNonNull(report, "report");
        ReportAmounts amounts = reportAmounts(report);
        BigDecimal release = money(amounts.good().add(amounts.scrap()), "Output-report WIP release");
        List<AccountRole> roles = new ArrayList<>();
        roles.add(AccountRole.WORK_IN_PROGRESS);
        if (amounts.hasGood()) {
            roles.add(AccountRole.INVENTORY);
        }
        if (amounts.hasScrap()) {
            roles.add(AccountRole.PRODUCTION_SCRAP_EXPENSE);
        }
        String sourceReference = "OUTPUT-REPORT:" + report.id();
        String payloadHash = fingerprint(report.entityId(), report.workOrderId(), report.id(),
                report.businessDate(), report.requestFingerprint(), report.lines(),
                report.residualWipOperationCostShares(), amounts.good(), amounts.scrap());
        PostingRequest request = new PostingRequest(report.entityId(), report.workOrderId(), null, null,
                null, report.id(), null, OUTPUT, sourceReference, report.businessDate(), release,
                payloadHash, journalReference("O", report.id()), "Production output report " + report.id(),
                List.copyOf(roles), null, amounts.hasGood(), true);
        return post(actor, request, accounts -> {
            List<JournalLineRequest> lines = new ArrayList<>();
            if (amounts.good().signum() > 0) {
                lines.add(line(accounts.get(AccountRole.INVENTORY), amounts.good(), ZERO,
                        "Good output report " + report.id()));
            }
            if (amounts.scrap().signum() > 0) {
                lines.add(line(accounts.get(AccountRole.PRODUCTION_SCRAP_EXPENSE), amounts.scrap(), ZERO,
                        "Accepted scrap report " + report.id()));
            }
            lines.add(line(accounts.get(AccountRole.WORK_IN_PROGRESS), ZERO, release,
                    "Good and scrap release for report " + report.id()));
            return List.copyOf(lines);
        });
    }

    private Long post(Actor actor, PostingRequest request,
                      Function<Map<AccountRole, AccountingAccount>, List<JournalLineRequest>> lineFactory) {
        requireTransaction();
        PostingEvent existing = existingEvent(request.entityId(), request.sourceType(), request.sourceReference());
        if (existing != null) {
            verifySameEvent(existing, request);
            if (existing.noJournal()) {
                return null;
            }
            verifyJournal(accounting.journal(actor, request.entityId(), existing.journalId()), request,
                    existing.journalId(), existing.wipAccountId(), existing.inventoryAccountId());
            return existing.journalId();
        }

        platform.legalEntity(actor, request.entityId());
        Map<AccountRole, AccountingAccount> accounts = mappedAccounts(actor, request);
        if (request.distinctInventoryWip() && accounts.get(AccountRole.WORK_IN_PROGRESS).id()
                == accounts.get(AccountRole.INVENTORY).id()) {
            throw new IllegalArgumentException("Work in progress and inventory must use distinct accounts.");
        }
        ensurePostingAccountIdentity(request, accounts);
        platform.requireOpenFiscalPeriodForPosting(actor, request.entityId(), request.businessDate());
        if (request.sourceExpenseRole() != null && request.amount().signum() > 0) {
            requireRecognizedExpenseBalance(actor, request, accounts.get(request.sourceExpenseRole()));
        }
        if (request.checkWorkOrderWip() && request.amount().compareTo(availableWorkOrderWip(request)) > 0) {
            throw new IllegalArgumentException("Output report releases more WIP cost than its work order has accumulated.");
        }
        if (request.amount().signum() == 0) {
            persistEvent(actor, request, accounts, null, true);
            platform.recordAuditEvent(actor, "Workflow recorded a zero-cent production WIP event "
                    + request.sourceType() + ":" + request.sourceReference() + " without a journal.");
            return null;
        }

        List<JournalLineRequest> lines = lineFactory.apply(accounts);
        if (lines.size() < 2) {
            throw new IllegalStateException("A positive production WIP event requires balanced journal lines.");
        }
        long journalId = accounting.postBalanced(actor, request.entityId(), request.journalReference(),
                request.sourceType(), request.sourceReference(), request.businessDate(), request.description(), lines);
        verifyJournal(accounting.journal(actor, request.entityId(), journalId), request, journalId,
                accounts.get(AccountRole.WORK_IN_PROGRESS).id(),
                accounts.get(AccountRole.INVENTORY) == null ? null : accounts.get(AccountRole.INVENTORY).id());
        persistEvent(actor, request, accounts, journalId, false);
        return journalId;
    }

    private Map<AccountRole, AccountingAccount> mappedAccounts(Actor actor, PostingRequest request) {
        Map<AccountRole, AccountingAccount> accounts = new EnumMap<>(AccountRole.class);
        for (AccountRole role : request.roles()) {
            accounts.put(role, accounting.requireMappedAccount(actor, request.entityId(), role));
        }
        return Map.copyOf(accounts);
    }

    private void requireRecognizedExpenseBalance(Actor actor, PostingRequest request, AccountingAccount expense) {
        BigDecimal balance = accounting.trialBalance(actor, request.entityId(), request.businessDate()).stream()
                .filter(row -> row.accountId() == expense.id()).map(TrialBalanceRow::debitBalance)
                .findFirst().orElse(ZERO);
        if (balance.compareTo(request.amount()) < 0) {
            throw new IllegalArgumentException("The mapped production expense account does not contain enough "
                    + "previously recognized cost to capitalize.");
        }
    }

    private void ensurePostingAccountIdentity(PostingRequest request, Map<AccountRole, AccountingAccount> accounts) {
        long workInProgressAccountId = accounts.get(AccountRole.WORK_IN_PROGRESS).id();
        long remappedWipCount = jdbc.queryForObject("SELECT COUNT(*) FROM workflow_wip_accounting_posting "
                        + "WHERE entity_id = ? AND work_order_id = ? AND wip_account_id <> ?", Long.class,
                request.entityId(), request.workOrderId(), workInProgressAccountId);
        if (remappedWipCount > 0) {
            throw new IllegalArgumentException("A work order cannot change its mapped WIP account after posting begins.");
        }
        AccountingAccount inventory = accounts.get(AccountRole.INVENTORY);
        if (inventory != null) {
            long remappedInventoryCount = jdbc.queryForObject("SELECT COUNT(*) FROM workflow_wip_accounting_posting "
                            + "WHERE entity_id = ? AND work_order_id = ? AND inventory_account_id IS NOT NULL "
                            + "AND inventory_account_id <> ?", Long.class, request.entityId(), request.workOrderId(),
                    inventory.id());
            if (remappedInventoryCount > 0) {
                throw new IllegalArgumentException("A work order cannot change its mapped Inventory account "
                        + "after posting begins.");
            }
        }
    }

    private BigDecimal availableWorkOrderWip(PostingRequest request) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(CASE WHEN source_type = ? THEN -amount ELSE amount END), 0) "
                        + "FROM workflow_wip_accounting_posting WHERE entity_id = ? AND work_order_id = ? "
                        + "AND source_type IN (?, ?, ?, ?)", BigDecimal.class, OUTPUT, request.entityId(),
                request.workOrderId(), MATERIAL, LABOR, OVERHEAD, OUTPUT);
    }

    private PostingEvent existingEvent(long entityId, String sourceType, String sourceReference) {
        return jdbc.query("SELECT work_order_id, production_run_id, confirmation_id, source_allocation_id, "
                        + "output_report_id, source_movement_id, business_date, amount, payload_hash, journal_id, "
                        + "no_journal, wip_account_id, inventory_account_id "
                        + "FROM workflow_wip_accounting_posting WHERE entity_id = ? AND source_type = ? "
                        + "AND source_reference = ? FOR UPDATE",
                (rs, row) -> new PostingEvent(rs.getLong("work_order_id"),
                        rs.getObject("production_run_id", Long.class), rs.getObject("confirmation_id", Long.class),
                        rs.getObject("source_allocation_id", Long.class), rs.getObject("output_report_id", Long.class),
                        rs.getObject("source_movement_id", Long.class), rs.getDate("business_date").toLocalDate(),
                        rs.getBigDecimal("amount"), rs.getString("payload_hash"),
                        rs.getObject("journal_id", Long.class), rs.getBoolean("no_journal"),
                        rs.getLong("wip_account_id"), rs.getObject("inventory_account_id", Long.class)),
                entityId, sourceType, sourceReference).stream().findFirst().orElse(null);
    }

    private void verifySameEvent(PostingEvent existing, PostingRequest request) {
        if (existing.workOrderId() != request.workOrderId()
                || !Objects.equals(existing.productionRunId(), request.productionRunId())
                || !Objects.equals(existing.confirmationId(), request.confirmationId())
                || !Objects.equals(existing.sourceAllocationId(), request.sourceAllocationId())
                || !Objects.equals(existing.outputReportId(), request.outputReportId())
                || !Objects.equals(existing.sourceMovementId(), request.sourceMovementId())
                || !existing.businessDate().equals(request.businessDate())
                || existing.amount().compareTo(request.amount()) != 0
                || !existing.payloadHash().equals(request.payloadHash())
                || existing.noJournal() != (request.amount().signum() == 0)
                || existing.noJournal() != (existing.journalId() == null)) {
            throw new IllegalArgumentException("Production WIP event identity already belongs to a different payload.");
        }
    }

    private void verifyJournal(JournalEntry journal, PostingRequest request, long journalId, long wipAccountId,
                               Long inventoryAccountId) {
        BigDecimal debits = journal.lines().stream().map(JournalLine::debit).reduce(ZERO, BigDecimal::add);
        BigDecimal credits = journal.lines().stream().map(JournalLine::credit).reduce(ZERO, BigDecimal::add);
        JournalLine wipLine = journal.lines().stream().filter(line -> line.accountId() == wipAccountId)
                .findFirst().orElse(null);
        BigDecimal expectedWipDebit = request.sourceType().equals(OUTPUT) ? ZERO : request.amount();
        BigDecimal expectedWipCredit = request.sourceType().equals(OUTPUT) ? request.amount() : ZERO;
        boolean correctWipLine = wipLine != null && wipLine.debit().compareTo(expectedWipDebit) == 0
                && wipLine.credit().compareTo(expectedWipCredit) == 0;
        boolean correctMaterialInventoryLine = true;
        if (request.sourceType().equals(MATERIAL)) {
            JournalLine inventoryLine = journal.lines().stream()
                    .filter(line -> line.accountId() == inventoryAccountId).findFirst().orElse(null);
            correctMaterialInventoryLine = inventoryLine != null && inventoryLine.debit().compareTo(ZERO) == 0
                    && inventoryLine.credit().compareTo(request.amount()) == 0;
        }
        if (journal.id() != journalId || journal.entityId() != request.entityId()
                || !journal.reference().equals(request.journalReference())
                || !journal.sourceType().equals(request.sourceType())
                || !journal.sourceReference().equals(request.sourceReference())
                || !journal.journalDate().equals(request.businessDate()) || journal.status() != JournalStatus.POSTED
                || debits.compareTo(request.amount()) != 0 || credits.compareTo(request.amount()) != 0
                || !correctWipLine || !correctMaterialInventoryLine) {
            throw new IllegalStateException("Accounting returned a journal inconsistent with the production WIP event.");
        }
    }

    private void persistEvent(Actor actor, PostingRequest request, Map<AccountRole, AccountingAccount> accounts,
                              Long journalId, boolean noJournal) {
        jdbc.update("INSERT INTO workflow_wip_accounting_posting (entity_id, source_type, source_reference, "
                        + "work_order_id, production_run_id, confirmation_id, source_allocation_id, output_report_id, "
                        + "source_movement_id, business_date, amount, payload_hash, journal_id, no_journal, "
                        + "wip_account_id, inventory_account_id, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                request.entityId(), request.sourceType(), request.sourceReference(), request.workOrderId(),
                request.productionRunId(), request.confirmationId(), request.sourceAllocationId(),
                request.outputReportId(), request.sourceMovementId(), request.businessDate(), request.amount(),
                request.payloadHash(), journalId, noJournal, accounts.get(AccountRole.WORK_IN_PROGRESS).id(),
                accounts.get(AccountRole.INVENTORY) == null ? null : accounts.get(AccountRole.INVENTORY).id(),
                actor.id());
    }

    private static ReportAmounts reportAmounts(OutputReport report) {
        BigDecimal good = ZERO;
        BigDecimal scrap = ZERO;
        boolean hasGood = false;
        boolean hasScrap = false;
        for (OutputReportLine line : report.lines()) {
            BigDecimal material = ZERO;
            for (var evidence : line.materialDispositionEvidence()) {
                BigDecimal allocatedCost = evidence.allocatedSourceCost().orElseThrow(() ->
                        new IllegalArgumentException("Output report lacks authoritative Inventory source cost."));
                material = material.add(money(allocatedCost, "Inventory disposition cost"));
            }
            BigDecimal operation = line.operationCostShares().stream().map(share -> share.amount())
                    .reduce(ZERO, BigDecimal::add);
            BigDecimal lineValue = money(material.add(operation), "Output disposition source value");
            if (line.disposition() == OutputDisposition.GOOD) {
                hasGood = true;
                if (line.valueAvailability() != OutputValueAvailability.AVAILABLE || line.acceptedValue().isEmpty()
                        || money(line.acceptedValue().orElseThrow().amount(), "Accepted output value")
                                .compareTo(lineValue) != 0) {
                    throw new IllegalArgumentException("Good output lacks matching accepted source-cost evidence.");
                }
                good = good.add(lineValue);
            } else if (line.disposition() == OutputDisposition.SCRAP) {
                hasScrap = true;
                scrap = scrap.add(lineValue);
            }
        }
        return new ReportAmounts(money(good, "Good output value"), money(scrap, "Scrap value"), hasGood, hasScrap);
    }

    private static JournalLineRequest line(AccountingAccount account, BigDecimal debit, BigDecimal credit,
                                           String memo) {
        return new JournalLineRequest(account.id(), debit, credit, null, memo);
    }

    private static BigDecimal money(BigDecimal value, String label) {
        if (value == null || value.signum() < 0) {
            throw new IllegalArgumentException(label + " must be nonnegative and present.");
        }
        try {
            BigDecimal normalized = value.setScale(2, RoundingMode.UNNECESSARY);
            if (normalized.precision() > 19) {
                throw new IllegalArgumentException(label + " exceeds supported precision.");
            }
            return normalized;
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException(label + " must be exact to cents.", exception);
        }
    }

    private static String journalReference(String eventCode, long eventId) {
        return "WIP-" + eventCode + "-" + Long.toString(eventId, 36).toUpperCase(java.util.Locale.ROOT);
    }

    private static String fingerprint(Object... values) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (Object value : values) {
                byte[] bytes = String.valueOf(value).getBytes(StandardCharsets.UTF_8);
                digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
                digest.update(bytes);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required for Workflow WIP event identity.", exception);
        }
    }

    private static void requireTransaction() {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Production WIP postings must join their owning Workflow transaction.");
        }
    }

    private record PostingRequest(long entityId, long workOrderId, Long productionRunId, Long confirmationId,
                                  Long sourceAllocationId, Long outputReportId, Long sourceMovementId,
                                  String sourceType, String sourceReference, LocalDate businessDate, BigDecimal amount,
                                  String payloadHash, String journalReference, String description,
                                  List<AccountRole> roles, AccountRole sourceExpenseRole,
                                  boolean distinctInventoryWip, boolean checkWorkOrderWip) {
        private PostingRequest {
            roles = List.copyOf(roles);
        }
    }

    private record PostingEvent(long workOrderId, Long productionRunId, Long confirmationId,
                                Long sourceAllocationId, Long outputReportId, Long sourceMovementId,
                                LocalDate businessDate, BigDecimal amount, String payloadHash,
                                Long journalId, boolean noJournal, long wipAccountId, Long inventoryAccountId) {}

    private record ReportAmounts(BigDecimal good, BigDecimal scrap, boolean hasGood, boolean hasScrap) {}
}