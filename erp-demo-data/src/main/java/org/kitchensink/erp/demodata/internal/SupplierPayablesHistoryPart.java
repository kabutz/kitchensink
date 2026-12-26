// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.kitchensink.erp.accounting.api.AccountMapping;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.PayableInvoice;
import org.kitchensink.erp.payables.api.PayableInvoiceKind;
import org.kitchensink.erp.payables.api.PayableInvoiceLineRequest;
import org.kitchensink.erp.payables.api.PayableInvoiceReceiptAllocationRequest;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayableMatchStatus;
import org.kitchensink.erp.payables.api.PayablePayment;
import org.kitchensink.erp.payables.api.PayablePaymentStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.payables.api.PaymentProposal;
import org.kitchensink.erp.payables.api.PaymentProposalStatus;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrder;
import org.kitchensink.erp.procurement.api.PurchaseOrderLine;
import org.kitchensink.erp.procurement.api.PurchaseReceiptMatchingSnapshot;
import org.kitchensink.erp.procurement.api.PurchaseReceiptMatchingSnapshotLine;
import org.kitchensink.erp.procurement.api.PurchaseReceiptValuationStatus;
import org.kitchensink.erp.treasury.api.BankAccount;
import org.kitchensink.erp.treasury.api.BankReconciliation;
import org.kitchensink.erp.treasury.api.BankStatement;
import org.kitchensink.erp.treasury.api.ExecutablePaymentBatch;
import org.kitchensink.erp.treasury.api.ExecutablePaymentBatchLine;
import org.kitchensink.erp.treasury.api.ExecutablePaymentBatchStatus;
import org.kitchensink.erp.treasury.api.MatchTarget;
import org.kitchensink.erp.treasury.api.MatchTargetType;
import org.kitchensink.erp.treasury.api.StatementLine;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.kitchensink.erp.workflow.api.WorkflowService;

/** Posts receipt-matched supplier invoices and settles a deterministic share for one company. */
public final class SupplierPayablesHistoryPart implements DemoPart {
    private static final String TAX_CATEGORY = "DEMO-STANDARD";
    private static final int INVOICES_PER_PROPOSAL = 100;
    private static final int PROPOSALS_PER_BATCH = 50;
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private record ReceiptEvidence(PurchaseOrder order, PurchaseReceiptMatchingSnapshot receipt) {}

    private final String companyCode;
    private final String shortCode;
    private final PlatformService platform;
    private final ProcurementService procurement;
    private final PayablesService payables;
    private final AccountingService accounting;
    private final TreasuryService treasury;
    private final WorkflowService workflow;

    /** Captures the public owner-module operations required for supplier settlements. */
    public SupplierPayablesHistoryPart(String companyCode, String shortCode, PlatformService platform,
                                       ProcurementService procurement, PayablesService payables,
                                       AccountingService accounting, TreasuryService treasury,
                                       WorkflowService workflow) {
        this.companyCode = companyCode;
        this.shortCode = shortCode;
        this.platform = platform;
        this.procurement = procurement;
        this.payables = payables;
        this.accounting = accounting;
        this.treasury = treasury;
        this.workflow = workflow;
    }

    /** {@inheritDoc} */
    @Override
    public String key() {
        return "SUPPLIER-PAYABLES-" + companyCode;
    }

    /** {@inheritDoc} */
    @Override
    public String title() {
        return "Supplier invoices and payments for " + companyCode;
    }

    /** {@inheritDoc} */
    @Override
    public DemoCounts load(DemoLoadContext context) {
        Actor actor = context.actor();
        LegalEntity entity = platform.legalEntities(actor).stream()
                .filter(candidate -> candidate.code().equals(companyCode)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Demo entity does not exist: " + companyCode));
        ensurePayablesAccounts(actor, entity.id());

        List<ReceiptEvidence> receipts = receiptEvidence(actor, entity);
        if (receipts.isEmpty()) {
            throw new IllegalStateException("Posted purchase-history receipts are missing for " + companyCode);
        }
        List<PayableInvoice> invoices = createInvoices(actor, entity, context, receipts);
        List<PayableInvoice> assetInvoices = assetInvoices(actor, entity.id());
        List<PayableInvoice> sourceCostInvoices = sourceCostInvoices(actor, entity.id());
        int paidCount = Math.max(1, invoices.size() / 2);
        List<PayableInvoice> paidInvoices = invoices.stream()
                .sorted(Comparator.comparing(PayableInvoice::invoiceDate).thenComparing(PayableInvoice::reference))
                .limit(paidCount)
                .toList();
        List<Long> proposalIds = createPaymentProposals(actor, entity, context.endDate(), paidInvoices);
        BigDecimal openingBalance = cashBalance(actor, entity.id(), context.endDate());
        List<PayablePayment> payments = executeBatches(actor, entity, context.endDate(), proposalIds);
        reconcilePayments(actor, entity, context.endDate(), openingBalance, payments);
        verifyPayablesBalance(actor, entity.id(), context.endDate(), invoices, assetInvoices, sourceCostInvoices);

        int batchCount = (proposalIds.size() + PROPOSALS_PER_BATCH - 1) / PROPOSALS_PER_BATCH;
        int otherRecords = 2 + proposalIds.size() + batchCount;
        return new DemoCounts(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                invoices.size(), payments.size(), otherRecords);
    }

    private List<ReceiptEvidence> receiptEvidence(Actor actor, LegalEntity entity) {
        List<ReceiptEvidence> evidence = new ArrayList<>();
        for (int page = 0; ; page++) {
            var receipts = procurement.searchReceipts(actor, entity.id(), "", page, 100);
            for (var receipt : receipts.entries()) {
                PurchaseOrder order = procurement.purchaseOrder(actor, entity.id(), receipt.purchaseOrderId());
                boolean purchaseHistoryOrder = order.reference().startsWith("DEMO-PO-HIST-" + shortCode + "-");
                boolean retailLateDeliveryOrder = companyCode.equals("DEMO-RETAIL")
                        && order.reference().startsWith("DEMO-PO-LATE-RTL-");
                boolean manufacturingRecipeOrder = companyCode.equals("DEMO-MFG")
                        && order.reference().startsWith("DEMO-PO-REC-MFG-");
                if (!purchaseHistoryOrder && !retailLateDeliveryOrder && !manufacturingRecipeOrder) continue;
                PurchaseReceiptMatchingSnapshot snapshot = procurement.receiptMatchingSnapshot(
                        actor, entity.id(), receipt.id());
                if (!entity.currency().equals(order.currency()) || !entity.currency().equals(snapshot.currency())) {
                    throw new IllegalStateException("Supplier receipt is not in the functional currency: "
                            + snapshot.reference());
                }
                evidence.add(new ReceiptEvidence(order, snapshot));
            }
            if (!receipts.hasNext()) break;
        }
        return evidence.stream().sorted(Comparator.comparing((ReceiptEvidence row) -> row.receipt().receivedOn())
                .thenComparing(row -> row.order().reference())
                .thenComparing(row -> row.receipt().reference())).toList();
    }

    private List<PayableInvoice> createInvoices(Actor actor, LegalEntity entity, DemoLoadContext context,
                                                List<ReceiptEvidence> receipts) {
        List<PayableInvoice> invoices = new ArrayList<>(receipts.size());
        int invoiceNumber = 0;
        for (ReceiptEvidence evidence : receipts) {
            invoiceNumber++;
            String reference = invoiceReference(invoiceNumber);
            long invoiceId = payables.createSupplierInvoice(actor, entity.id(), reference, reference + "-KEY",
                    evidence.receipt().supplierId(), evidence.order().id(), evidence.receipt().receivedOn(),
                    evidence.receipt().reference() + "-INVOICE", invoiceLines(evidence));
            payables.matchInvoice(actor, entity.id(), invoiceId);
            PayableInvoice invoice = payables.invoice(actor, entity.id(), invoiceId);
            if (invoice.matchStatus() != PayableMatchStatus.MATCHED) {
                throw new IllegalStateException("Receipt-matched supplier invoice did not match: " + reference);
            }
            if (invoice.status() == PayableInvoiceStatus.MATCHED) {
                payables.submitForApproval(actor, entity.id(), invoiceId, null);
                invoice = payables.invoice(actor, entity.id(), invoiceId);
            }
            if (invoice.status() == PayableInvoiceStatus.PENDING_APPROVAL) {
                payables.approve(actor, entity.id(), invoiceId, "Approve matched demo receipt invoice");
                invoice = payables.invoice(actor, entity.id(), invoiceId);
            }
            if (invoice.status() != PayableInvoiceStatus.APPROVED) {
                throw new IllegalStateException("Matched supplier invoice is not approved: " + reference);
            }
            payables.postInvoice(actor, entity.id(), invoiceId);
            PayableInvoice posted = payables.invoice(actor, entity.id(), invoiceId);
            if (posted.status() != PayableInvoiceStatus.POSTED || posted.journalId() == null
                    || posted.invoiceDate().isBefore(context.historyStartsOn())
                    || posted.invoiceDate().isAfter(context.endDate())) {
                throw new IllegalStateException("Supplier invoice did not post inside the history window: " + reference);
            }
            invoices.add(posted);
        }
        return List.copyOf(invoices);
    }

    private List<PayableInvoiceLineRequest> invoiceLines(ReceiptEvidence evidence) {
        Map<Integer, List<PurchaseReceiptMatchingSnapshotLine>> grouped = new TreeMap<>();
        for (PurchaseReceiptMatchingSnapshotLine line : evidence.receipt().lines()) {
            if (line.valuationStatus() != PurchaseReceiptValuationStatus.AVAILABLE || line.baseQuantity() == null
                    || line.sourceUnitPrice() == null) {
                throw new IllegalStateException("Purchase-history receipt lacks immutable matching evidence: "
                        + evidence.receipt().reference());
            }
            grouped.computeIfAbsent(line.orderLineNumber(), ignored -> new ArrayList<>()).add(line);
        }
        List<PayableInvoiceLineRequest> requests = new ArrayList<>(grouped.size());
        for (Map.Entry<Integer, List<PurchaseReceiptMatchingSnapshotLine>> entry : grouped.entrySet()) {
            PurchaseOrderLine orderLine = evidence.order().lines().stream()
                    .filter(line -> line.lineNumber() == entry.getKey()).findFirst()
                    .orElseThrow(() -> new IllegalStateException("Receipt refers to a missing purchase-order line."));
            BigDecimal quantity = entry.getValue().stream().map(PurchaseReceiptMatchingSnapshotLine::quantity)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            List<PayableInvoiceReceiptAllocationRequest> allocations = entry.getValue().stream()
                    .map(line -> new PayableInvoiceReceiptAllocationRequest(evidence.receipt().receiptId(),
                            line.lineNumber(), line.baseQuantity()))
                    .toList();
            boolean changedSourcePrice = entry.getValue().stream()
                    .anyMatch(line -> line.sourceUnitPrice().compareTo(orderLine.unitPrice()) != 0);
            if (changedSourcePrice) {
                throw new IllegalStateException("Purchase-history receipt price differs from its purchase order.");
            }
            requests.add(new PayableInvoiceLineRequest(orderLine.lineNumber(), quantity, orderLine.unitPrice(),
                    TAX_CATEGORY, null, null, allocations));
        }
        return List.copyOf(requests);
    }

    private List<Long> createPaymentProposals(Actor actor, LegalEntity entity, LocalDate asOf,
                                               List<PayableInvoice> invoices) {
        Set<Long> suppliers = new HashSet<>();
        invoices.forEach(invoice -> suppliers.add(invoice.supplierId()));
        if (suppliers.size() != 1) {
            throw new IllegalStateException("One demo payment batch must contain a single supplier.");
        }
        long supplierId = suppliers.iterator().next();
        List<Long> proposalIds = new ArrayList<>();
        for (int start = 0, proposalNumber = 1; start < invoices.size();
             start += INVOICES_PER_PROPOSAL, proposalNumber++) {
            List<Long> invoiceIds = invoices.subList(start, Math.min(start + INVOICES_PER_PROPOSAL, invoices.size()))
                    .stream().map(PayableInvoice::id).toList();
            String reference = "DEMO-AP-PROP-" + shortCode + "-" + sequence(proposalNumber);
            long proposalId = payables.createPaymentProposal(actor, entity.id(), reference, reference + "-KEY",
                    asOf, supplierId, invoiceIds);
            PaymentProposal proposal = payables.paymentProposal(actor, entity.id(), proposalId);
            if (proposal.status() != PaymentProposalStatus.DRAFT || proposal.lines().size() != invoiceIds.size()) {
                throw new IllegalStateException("Demo supplier payment proposal is incomplete: " + reference);
            }
            proposalIds.add(proposalId);
        }
        return List.copyOf(proposalIds);
    }

    private List<PayablePayment> executeBatches(Actor actor, LegalEntity entity, LocalDate paymentDate,
                                                List<Long> proposalIds) {
        List<PayablePayment> payments = new ArrayList<>();
        int batchNumber = 0;
        for (int start = 0; start < proposalIds.size(); start += PROPOSALS_PER_BATCH) {
            batchNumber++;
            List<Long> batchProposalIds = proposalIds.subList(start,
                    Math.min(start + PROPOSALS_PER_BATCH, proposalIds.size()));
            String reference = "DEMO-AP-BATCH-" + shortCode + "-" + sequence(batchNumber);
            ExecutablePaymentBatch batch = workflow.createExecutablePaymentBatch(actor, entity.id(), reference,
                    reference + "-KEY", paymentDate, batchProposalIds);
            workflow.approveExecutablePaymentBatch(actor, entity.id(), batch.id());
            ExecutablePaymentBatch executed = workflow.executeExecutablePaymentBatch(actor, entity.id(), batch.id());
            if (executed.status() != ExecutablePaymentBatchStatus.EXECUTED) {
                throw new IllegalStateException("Demo supplier payment batch did not execute: " + reference);
            }
            for (ExecutablePaymentBatchLine line : executed.lines()) {
                if (line.payablePaymentId() == null) {
                    throw new IllegalStateException("Executed supplier batch has no Payables payment result.");
                }
                PayablePayment payment = payables.payment(actor, entity.id(), line.payablePaymentId());
                PaymentProposal proposal = payables.paymentProposal(actor, entity.id(), line.paymentProposalId());
                if (proposal.status() != PaymentProposalStatus.EXECUTED
                        || payment.status() != PayablePaymentStatus.ALLOCATED
                        || payment.amount().compareTo(payment.allocatedAmount()) != 0
                        || payment.amount().compareTo(line.amount()) != 0 || !payment.paymentDate().equals(paymentDate)) {
                    throw new IllegalStateException("Supplier payment did not settle its proposal in full.");
                }
                payments.add(payment);
            }
        }
        if (payments.isEmpty()) {
            throw new IllegalStateException("No supplier payments were created for " + companyCode);
        }
        return List.copyOf(payments);
    }

    private void reconcilePayments(Actor actor, LegalEntity entity, LocalDate asOf, BigDecimal openingBalance,
                                   List<PayablePayment> payments) {
        BigDecimal paymentTotal = payments.stream().map(PayablePayment::amount)
                .reduce(ZERO, BigDecimal::add).setScale(2, RoundingMode.UNNECESSARY);
        BigDecimal closingBalance = openingBalance.subtract(paymentTotal).setScale(2, RoundingMode.UNNECESSARY);
        if (closingBalance.signum() < 0) {
            throw new IllegalStateException("Demo supplier payments exceed the available cash balance.");
        }
        long bankId = treasury.createBankAccount(actor, entity.id(), "DEMO-BANK-" + shortCode,
                "Fictional supplier settlement account", entity.currency(), "SIM00DEMO" + shortCode + "0000000001");
        String csv = statementCsv(entity.currency(), payments);
        long statementId = treasury.importStatement(actor, entity.id(), bankId, "DEMO-AP-STMT-" + shortCode,
                asOf, openingBalance, closingBalance, csv, "DEMO-AP-STMT-KEY-" + shortCode);
        BankStatement statement = treasury.statement(actor, entity.id(), statementId);
        Map<String, PayablePayment> paymentsByReference = new HashMap<>();
        for (PayablePayment payment : payments) {
            if (paymentsByReference.put(payment.reference(), payment) != null) {
                throw new IllegalStateException("Demo supplier payment references must be unique.");
            }
        }
        if (statement.lines().size() != payments.size()) {
            throw new IllegalStateException("Treasury statement does not contain every supplier payment.");
        }
        for (StatementLine line : statement.lines()) {
            PayablePayment payment = paymentsByReference.remove(line.reference());
            if (payment == null || !line.currency().equals(entity.currency())
                    || line.amount().abs().compareTo(payment.amount()) != 0) {
                throw new IllegalStateException("Treasury statement line does not match its supplier payment.");
            }
            treasury.matchLines(actor, entity.id(), line.id(), List.of(
                    new MatchTarget(MatchTargetType.PAYABLE_PAYMENT, payment.id(), payment.amount())));
        }
        if (!paymentsByReference.isEmpty()) {
            throw new IllegalStateException("A supplier payment is missing from the Treasury statement.");
        }
        BankAccount bank = treasury.bankAccount(actor, entity.id(), bankId);
        if (!bank.currency().equals(entity.currency())) {
            throw new IllegalStateException("Treasury settlement account is not in the functional currency.");
        }
        BankReconciliation reconciliation = treasury.reconcileReport(actor, entity.id(), bankId, asOf);
        if (statement.openingBalance().compareTo(openingBalance) != 0
                || statement.closingBalance().compareTo(closingBalance) != 0
                || reconciliation.statementBalance().compareTo(reconciliation.bookBalance()) != 0
                || reconciliation.difference().compareTo(ZERO) != 0
                || !reconciliation.unmatchedStatementLines().isEmpty()) {
            throw new IllegalStateException("Treasury bank balance does not reconcile to the Cash ledger.");
        }
    }

    private BigDecimal cashBalance(Actor actor, long entityId, LocalDate asOf) {
        AccountingAccount cash = accounting.requireMappedAccount(actor, entityId, AccountRole.CASH);
        TrialBalanceRow row = accounting.trialBalance(actor, entityId, asOf).stream()
                .filter(candidate -> candidate.accountId() == cash.id()).findFirst()
                .orElseThrow(() -> new IllegalStateException("Cash account is missing from the trial balance."));
        return row.debitBalance().subtract(row.creditBalance()).setScale(2, RoundingMode.UNNECESSARY);
    }

    private List<PayableInvoice> assetInvoices(Actor actor, long entityId) {
        List<PayableInvoice> invoices = new ArrayList<>();
        String prefix = "DEMO-FA-INV-" + shortCode + "-";
        for (int page = 0; ; page++) {
            var result = payables.searchInvoices(actor, entityId, "", PayableInvoiceStatus.POSTED, page, 100);
            invoices.addAll(result.entries().stream().filter(invoice -> invoice.purchaseOrderId() == null
                    && invoice.reference().startsWith(prefix)).toList());
            if (!result.hasNext()) return List.copyOf(invoices);
        }
    }

    private List<PayableInvoice> sourceCostInvoices(Actor actor, long entityId) {
        if (!companyCode.equals("DEMO-MFG")) {
            return List.of();
        }
        List<PayableInvoice> invoices = new ArrayList<>();
        for (int page = 0; ; page++) {
            var result = payables.searchInvoices(actor, entityId, ManufacturingSourceCostPart.OVERHEAD_REFERENCE_PREFIX,
                    PayableInvoiceStatus.POSTED, page, 100);
            invoices.addAll(result.entries().stream().filter(invoice -> invoice.invoiceKind() == PayableInvoiceKind.EXPENSE
                    && invoice.purchaseOrderId() == null
                    && invoice.reference().startsWith(ManufacturingSourceCostPart.OVERHEAD_REFERENCE_PREFIX)).toList());
            if (!result.hasNext()) return List.copyOf(invoices);
        }
    }

    private void verifyPayablesBalance(Actor actor, long entityId, LocalDate asOf, List<PayableInvoice> invoices,
                                       List<PayableInvoice> assetInvoices,
                                       List<PayableInvoice> sourceCostInvoices) {
        BigDecimal openInvoiceBalance = Stream.concat(Stream.concat(invoices.stream(), assetInvoices.stream()),
                        sourceCostInvoices.stream())
                .map(invoice -> payables.invoice(actor, entityId, invoice.id()))
                .map(PayableInvoice::openBalance).reduce(ZERO, BigDecimal::add);
        BigDecimal agingBalance = payables.aging(actor, entityId, asOf).stream()
                .map(bucket -> bucket.amount()).reduce(ZERO, BigDecimal::add);
        if (openInvoiceBalance.compareTo(agingBalance) != 0) {
            throw new IllegalStateException("Payables aging does not reconcile to the demo supplier invoices.");
        }
        AccountingAccount payable = accounting.requireMappedAccount(actor, entityId, AccountRole.ACCOUNTS_PAYABLE);
        TrialBalanceRow row = accounting.trialBalance(actor, entityId, asOf).stream()
                .filter(candidate -> candidate.accountId() == payable.id()).findFirst()
                .orElseThrow(() -> new IllegalStateException("Payables control account is missing from the trial balance."));
        if (row.creditBalance().subtract(row.debitBalance()).compareTo(openInvoiceBalance) != 0) {
            throw new IllegalStateException("Payables invoices do not reconcile to the AP control account.");
        }
    }

    private void ensurePayablesAccounts(Actor actor, long entityId) {
        List<AccountMapping> mappings = accounting.accountMappings(actor, entityId);
        Set<AccountRole> mappedRoles = new HashSet<>();
        mappings.forEach(mapping -> mappedRoles.add(mapping.role()));
        List<AccountingAccount> accounts = accounting.accounts(actor, entityId, true);
        ensureAccount(actor, entityId, accounts, mappedRoles, AccountRole.ACCOUNTS_PAYABLE,
                "2100", "Trade payables", AccountType.LIABILITY);
        ensureAccount(actor, entityId, accounts, mappedRoles, AccountRole.INPUT_VAT,
                "1400", "Recoverable input VAT", AccountType.ASSET);
        ensureAccount(actor, entityId, accounts, mappedRoles, AccountRole.EXPENSE,
                "5900", "Purchase price variance expense", AccountType.EXPENSE);
        accounting.requireMappedAccount(actor, entityId, AccountRole.RECEIPT_ACCRUAL);
        accounting.requireMappedAccount(actor, entityId, AccountRole.CASH);
    }

    private void ensureAccount(Actor actor, long entityId, List<AccountingAccount> accounts,
                               Set<AccountRole> mappedRoles, AccountRole role, String code,
                               String name, AccountType type) {
        if (mappedRoles.contains(role)) return;
        AccountingAccount account = accounts.stream().filter(candidate -> candidate.code().equals(code))
                .findFirst().orElse(null);
        long accountId;
        if (account == null) {
            accountId = accounting.createAccount(actor, entityId, code, name, type, null);
        } else {
            if (account.type() != type) {
                throw new IllegalStateException("Demo ledger account has an unexpected type: " + code);
            }
            accountId = account.id();
        }
        accounting.mapAccount(actor, entityId, role, accountId);
        mappedRoles.add(role);
    }

    private String statementCsv(String currency, List<PayablePayment> payments) {
        StringBuilder csv = new StringBuilder(
                "bookingDate,valueDate,amount,currency,counterparty,reference,externalId\n");
        for (int index = 0; index < payments.size(); index++) {
            PayablePayment payment = payments.get(index);
            LocalDate paymentDate = payment.paymentDate();
            csv.append(paymentDate).append(',').append(paymentDate).append(',')
                    .append(payment.amount().negate().setScale(2, RoundingMode.UNNECESSARY).toPlainString())
                    .append(',').append(currency).append(',').append(payment.supplierReference()).append(',')
                    .append(payment.reference()).append(',').append("DEMO-AP-EXT-").append(shortCode).append('-')
                    .append(sequence(index + 1)).append('\n');
        }
        return csv.toString();
    }

    private String invoiceReference(int number) {
        return "DEMO-AP-HIST-" + shortCode + "-" + sequence(number);
    }

    private static String sequence(int number) {
        return String.format(Locale.ROOT, "%04d", number);
    }
}