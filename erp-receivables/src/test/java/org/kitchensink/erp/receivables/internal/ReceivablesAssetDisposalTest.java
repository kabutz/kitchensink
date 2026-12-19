// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLine;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.receivables.api.AssetDisposalReceivable;
import org.kitchensink.erp.receivables.api.AssetDisposalReceivableStatus;
import org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableCreditLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceSourceType;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;

/** Receivables-owned fixed-asset disposal proceeds: examples 012, 012T, 013 and 018 plus guards. */
@SpringBootTest(classes = ReceivablesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:receivables_asset_disposal;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.aop.proxy-target-class=false",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/quotations/db/migration,"
                + "classpath:META-INF/kitchensink/sales/db/migration,"
                + "classpath:META-INF/kitchensink/fulfillment/db/migration,"
                + "classpath:META-INF/kitchensink/receivables/db/migration"
})
@Transactional
@Rollback
class ReceivablesAssetDisposalTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired private ReceivablesService receivables;
    @Autowired private AccountingService accounting;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private PricingService pricing;
    @Autowired private JdbcTemplate jdbc;

    private String suffix;
    private long accountId;
    private String vat0;
    private String vat20;
    private String vatInclusive;
    private long disposalId;

    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        disposalId = 700L + RUN.get();
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        }
        if (jdbc.queryForObject("SELECT COUNT(*) FROM accounting_account_mapping WHERE entity_id = 1 "
                + "AND role = 'ASSET_DISPOSAL_CLEARING'", Integer.class) == 0) {
            long clearing = accounting.createAccount(ADMIN, 1, "1890", "Asset disposal clearing",
                    AccountType.ASSET, null);
            accounting.mapAccount(ADMIN, 1, AccountRole.ASSET_DISPOSAL_CLEARING, clearing);
        }
        accountId = crm.createAccount(ADMIN, 1, "DSP-CUST-" + suffix, "Disposal buyer " + suffix,
                org.kitchensink.erp.crm.api.AccountType.ORGANIZATION, null, "DSP-CUSTOMER-" + suffix, null);
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        vat0 = taxCategory("DSP0-", BigDecimal.ZERO, false);
        vat20 = taxCategory("DSP20-", new BigDecimal("20"), false);
        vatInclusive = taxCategory("DSPIN-", new BigDecimal("20"), true);
        receivables.configurePaymentTerms(ADMIN, 1, 30);
    }

    private String taxCategory(String prefix, BigDecimal rate, boolean inclusive) {
        String code = prefix + suffix;
        pricing.createTaxCategory(ADMIN, 1, code, "Disposal tax " + code);
        pricing.createTaxRule(ADMIN, 1, code, rate, inclusive, LocalDate.of(2020, 1, 1),
                LocalDate.of(2099, 12, 31));
        return code;
    }

    private long create(String key, long disposal, String obligation, String net, String tax) {
        return receivables.createAssetDisposalReceivable(ADMIN, 1, "DSP-" + key + "-" + suffix,
                "DSP-KEY-" + key + "-" + suffix, disposal, obligation, accountId, new BigDecimal(net), "EUR",
                DATE, tax);
    }

    private BigDecimal balance(AccountRole role, boolean credit) {
        long id = accounting.requireMappedAccount(VIEWER, 1, role).id();
        var row = accounting.trialBalance(VIEWER, 1, DATE).stream().filter(r -> r.accountId() == id)
                .findFirst();
        return row.map(r -> credit ? r.creditTotal() : r.debitTotal()).orElse(BigDecimal.ZERO);
    }

    private JournalEntry journal(long invoiceId) {
        return accounting.journal(VIEWER, 1, receivables.invoice(VIEWER, 1, invoiceId).journalId());
    }

    /** Example 012: Dr AR 350, Cr clearing 350, no revenue and no VAT line; full settlement. */
    @Test
    void example012PostsToClearingWithoutRevenueAndSettles() {
        BigDecimal clearingBefore = balance(AccountRole.ASSET_DISPOSAL_CLEARING, true);
        BigDecimal revenueBefore = balance(AccountRole.REVENUE, true);
        long id = create("012", disposalId, "SALE-012", "350.00", vat0);
        AssetDisposalReceivable draft = receivables.assetDisposalReceivable(VIEWER, 1, id);
        assertEquals(AssetDisposalReceivableStatus.DRAFT, draft.status());
        assertEquals(disposalId, draft.confirmedDisposalId());
        assertEquals("SALE-012", draft.buyerObligationReference());
        assertEquals("admin", draft.assertedBy());
        assertEquals(new BigDecimal("350.00"), draft.grossAmount());
        assertEquals(ReceivableInvoiceSourceType.ASSET_DISPOSAL, receivables.invoice(VIEWER, 1, id).sourceType());
        assertEquals(id, receivables.assetDisposalReceivableForDisposal(VIEWER, 1, disposalId).invoiceId());

        receivables.postAssetDisposalReceivable(ADMIN, 1, id);
        List<JournalLine> lines = journal(id).lines();
        assertEquals(2, lines.size());
        assertEquals(new BigDecimal("350.00"), lines.get(0).debit());
        assertEquals(new BigDecimal("350.00"), lines.get(1).credit());
        assertEquals(clearingBefore.add(new BigDecimal("350.00")),
                balance(AccountRole.ASSET_DISPOSAL_CLEARING, true));
        assertEquals(revenueBefore, balance(AccountRole.REVENUE, true));
        assertEquals(AssetDisposalReceivableStatus.POSTED, receivables.assetDisposalReceivable(VIEWER, 1, id).status());
        assertEquals(DATE.plusDays(30), receivables.invoice(VIEWER, 1, id).dueDate());

        long payment = receivables.recordPayment(ADMIN, 1, "DSP-PAY-" + suffix, "DSP-PAY-KEY-" + suffix,
                accountId, new BigDecimal("350.00"), "EUR", DATE);
        receivables.allocatePayment(ADMIN, 1, payment, id, new BigDecimal("350.00"));
        assertEquals(AssetDisposalReceivableStatus.SETTLED, receivables.assetDisposalReceivable(VIEWER, 1, id).status());
        assertEquals(clearingBefore.add(new BigDecimal("350.00")),
                balance(AccountRole.ASSET_DISPOSAL_CLEARING, true));
    }

    /** Example 012T: 20% exclusive tax is 70.00 and stays out of clearing. */
    @Test
    void example012TPostsOutputVatSeparately() {
        long id = create("012T", disposalId, "SALE-012T", "350.00", vat20);
        AssetDisposalReceivable draft = receivables.assetDisposalReceivable(VIEWER, 1, id);
        assertEquals(new BigDecimal("70.00"), draft.taxAmount());
        assertEquals(new BigDecimal("420.00"), draft.grossAmount());
        assertEquals(new BigDecimal("20"), draft.taxRate().stripTrailingZeros().setScale(0));
        receivables.postAssetDisposalReceivable(ADMIN, 1, id);
        List<JournalLine> lines = journal(id).lines();
        assertEquals(3, lines.size());
        assertEquals(new BigDecimal("420.00"), lines.get(0).debit());
        assertEquals(new BigDecimal("350.00"), lines.get(1).credit());
        assertEquals(new BigDecimal("70.00"), lines.get(2).credit());
    }

    /** Example 013: partial receipt leaves 50.00 open and over-allocation is rejected. */
    @Test
    void example013PartialSettlementAndOverAllocation() {
        long id = create("013", disposalId, "SALE-013", "250.00", vat0);
        receivables.postAssetDisposalReceivable(ADMIN, 1, id);
        long first = receivables.recordPayment(ADMIN, 1, "DSP-P1-" + suffix, "DSP-P1-KEY-" + suffix,
                accountId, new BigDecimal("200.00"), "EUR", DATE);
        receivables.allocatePayment(ADMIN, 1, first, id, new BigDecimal("200.00"));
        AssetDisposalReceivable partial = receivables.assetDisposalReceivable(VIEWER, 1, id);
        assertEquals(AssetDisposalReceivableStatus.PARTIALLY_SETTLED, partial.status());
        assertEquals(new BigDecimal("50.00"), partial.openBalance());
        long second = receivables.recordPayment(ADMIN, 1, "DSP-P2-" + suffix, "DSP-P2-KEY-" + suffix,
                accountId, new BigDecimal("300.00"), "EUR", DATE);
        assertThrows(IllegalArgumentException.class,
                () -> receivables.allocatePayment(ADMIN, 1, second, id, new BigDecimal("51.00")));
        receivables.allocatePayment(ADMIN, 1, second, id, new BigDecimal("50.00"));
        assertEquals(AssetDisposalReceivableStatus.SETTLED, receivables.assetDisposalReceivable(VIEWER, 1, id).status());
    }

    /** Example 018: zero proceeds create no receivable. */
    @Test
    void zeroAndInvalidProceedsAreRejectedWithoutWrites() {
        int before = jdbc.queryForObject("SELECT COUNT(*) FROM receivables_invoice", Integer.class);
        for (String net : List.of("0.00", "-1.00", "10.001")) {
            assertThrows(IllegalArgumentException.class, () -> create("018", disposalId, "SALE-018", net, vat0));
        }
        assertEquals(before, jdbc.queryForObject("SELECT COUNT(*) FROM receivables_invoice", Integer.class));
    }

    /** Exact retries return the same invoice; any change or second claim on the disposal is rejected. */
    @Test
    void idempotencyAndConflicts() {
        long id = create("IDEM", disposalId, "SALE-1", "100.00", vat0);
        int invoices = jdbc.queryForObject("SELECT COUNT(*) FROM receivables_invoice", Integer.class);
        int audits = jdbc.queryForObject("SELECT COUNT(*) FROM receivables_invoice_history", Integer.class);
        assertEquals(id, create("IDEM", disposalId, "SALE-1", "100.00", vat0));
        assertEquals(invoices, jdbc.queryForObject("SELECT COUNT(*) FROM receivables_invoice", Integer.class));
        assertEquals(audits, jdbc.queryForObject("SELECT COUNT(*) FROM receivables_invoice_history", Integer.class));
        assertThrows(IllegalArgumentException.class, () -> create("IDEM", disposalId, "SALE-2", "100.00", vat0));
        assertThrows(IllegalArgumentException.class, () -> create("IDEM", disposalId, "SALE-1", "101.00", vat0));
        assertThrows(IllegalArgumentException.class, () -> create("IDEM", disposalId, "SALE-1", "100.00", vat20));
        assertThrows(IllegalArgumentException.class, () -> create("IDEM", disposalId + 1, "SALE-1", "100.00", vat0));
        assertThrows(IllegalArgumentException.class, () -> create("OTHER", disposalId, "SALE-1", "100.00", vat0));
        assertEquals(invoices, jdbc.queryForObject("SELECT COUNT(*) FROM receivables_invoice", Integer.class));
    }

    /** Tax, currency, customer, actor and input validation fails before any write. */
    @Test
    void validationRejectsBeforeWrites() {
        int before = jdbc.queryForObject("SELECT COUNT(*) FROM receivables_invoice", Integer.class);
        assertThrows(IllegalArgumentException.class, () -> create("V1", disposalId, "SALE", "10.00", vatInclusive));
        assertThrows(IllegalArgumentException.class, () -> create("V2", disposalId, "SALE", "10.00", "NO-SUCH-" + suffix));
        assertThrows(IllegalArgumentException.class, () -> receivables.createAssetDisposalReceivable(ADMIN, 1,
                "DSP-V3-" + suffix, "DSP-KEY-V3-" + suffix, disposalId, "SALE", accountId,
                new BigDecimal("10.00"), "USD", DATE, vat0));
        assertThrows(IllegalArgumentException.class, () -> receivables.createAssetDisposalReceivable(ADMIN, 1,
                "DSP-V4-" + suffix, "DSP-KEY-V4-" + suffix, disposalId, " ", accountId,
                new BigDecimal("10.00"), "EUR", DATE, vat0));
        assertThrows(IllegalArgumentException.class, () -> receivables.createAssetDisposalReceivable(ADMIN, 1,
                "DSP-V5-" + suffix, "DSP-KEY-V5-" + suffix, 0, "SALE", accountId,
                new BigDecimal("10.00"), "EUR", DATE, vat0));
        assertThrows(IllegalArgumentException.class, () -> receivables.createAssetDisposalReceivable(ADMIN, 1,
                "DSP-V6-" + suffix, "DSP-KEY-V6-" + suffix, disposalId, "SALE", accountId + 9999,
                new BigDecimal("10.00"), "EUR", DATE, vat0));
        assertThrows(SecurityException.class, () -> receivables.createAssetDisposalReceivable(VIEWER, 1,
                "DSP-V7-" + suffix, "DSP-KEY-V7-" + suffix, disposalId, "SALE", accountId,
                new BigDecimal("10.00"), "EUR", DATE, vat0));
        assertEquals(before, jdbc.queryForObject("SELECT COUNT(*) FROM receivables_invoice", Integer.class));
    }

    /** The generic posting and preview paths cannot post disposal proceeds as revenue. */
    @Test
    void genericPostingPathsRejectDisposalInvoices() {
        long id = create("GEN", disposalId, "SALE", "100.00", vat0);
        assertThrows(IllegalArgumentException.class, () -> receivables.postInvoice(ADMIN, 1, id));
        assertThrows(IllegalArgumentException.class, () -> receivables.previewInvoicePosting(VIEWER, 1, id));
        assertEquals(ReceivableInvoiceStatus.DRAFT, receivables.invoice(VIEWER, 1, id).status());
        assertThrows(SecurityException.class, () -> receivables.postAssetDisposalReceivable(VIEWER, 1, id));
    }

    /** A draft is cancelled with its history preserved; a posted receivable cannot be cancelled. */
    @Test
    void cancellationOnlyForDraftsAndKeepsIdempotencyRecord() {
        long draft = create("CAN", disposalId, "SALE", "100.00", vat0);
        assertThrows(IllegalArgumentException.class,
                () -> receivables.cancelDraftAssetDisposalReceivable(ADMIN, 1, draft, " "));
        receivables.cancelDraftAssetDisposalReceivable(ADMIN, 1, draft, "Buyer withdrew");
        assertEquals(AssetDisposalReceivableStatus.CANCELLED,
                receivables.assetDisposalReceivable(VIEWER, 1, draft).status());
        assertEquals(draft, create("CAN", disposalId, "SALE", "100.00", vat0));
        assertThrows(IllegalArgumentException.class, () -> receivables.postAssetDisposalReceivable(ADMIN, 1, draft));
        long posted = create("CAN2", disposalId + 5000, "SALE", "100.00", vat0);
        receivables.postAssetDisposalReceivable(ADMIN, 1, posted);
        assertThrows(IllegalArgumentException.class,
                () -> receivables.cancelDraftAssetDisposalReceivable(ADMIN, 1, posted, "Too late"));
        assertThrows(IllegalArgumentException.class, () -> receivables.postAssetDisposalReceivable(ADMIN, 1, posted));
    }

    /** createCreditNote rejects both a draft and a posted disposal invoice with no side effects. */
    @Test
    void createCreditNoteRejectsDisposalInvoices() {
        long draft = create("CR1", disposalId, "SALE", "100.00", vat0);
        long posted = create("CR2", disposalId + 5000, "SALE", "100.00", vat0);
        receivables.postAssetDisposalReceivable(ADMIN, 1, posted);
        int credits = jdbc.queryForObject("SELECT COUNT(*) FROM receivables_credit_note", Integer.class);
        int history = jdbc.queryForObject("SELECT COUNT(*) FROM receivables_invoice_history", Integer.class);
        var accountBalances = accounting.trialBalance(VIEWER, 1, DATE);
        for (long invoiceId : List.of(draft, posted)) {
            assertThrows(IllegalArgumentException.class, () -> receivables.createCreditNote(ADMIN, 1,
                    "DSP-CN-" + invoiceId, "DSP-CN-KEY-" + invoiceId, invoiceId, DATE,
                    List.of(new ReceivableCreditLineRequest(1, BigDecimal.ONE))));
        }
        assertEquals(credits, jdbc.queryForObject("SELECT COUNT(*) FROM receivables_credit_note", Integer.class));
        assertEquals(history, jdbc.queryForObject("SELECT COUNT(*) FROM receivables_invoice_history", Integer.class));
        assertEquals(accountBalances, accounting.trialBalance(VIEWER, 1, DATE));
        assertEquals(new BigDecimal("100.00"), receivables.invoice(VIEWER, 1, posted).openBalance());
    }

    /** postCreditNote repeats the guard for a draft that already existed against a disposal invoice. */
    @Test
    void postCreditNoteRejectsPreExistingDraftAgainstDisposalInvoice() {
        long manual = receivables.createManualInvoice(ADMIN, 1, "DSP-MAN-" + suffix, "DSP-MAN-KEY-" + suffix,
                accountId, "EUR", DATE, "DE", List.of(new ManualInvoiceLineRequest(null, "Service", BigDecimal.ONE,
                        new BigDecimal("100.00"), vat0)));
        receivables.postInvoice(ADMIN, 1, manual);
        long credit = receivables.createCreditNote(ADMIN, 1, "DSP-LEG-" + suffix, "DSP-LEG-KEY-" + suffix,
                manual, DATE, List.of(new ReceivableCreditLineRequest(1, BigDecimal.ONE)));
        long posted = create("LEG", disposalId, "SALE", "100.00", vat0);
        receivables.postAssetDisposalReceivable(ADMIN, 1, posted);
        jdbc.update("UPDATE receivables_credit_note SET invoice_id = ? WHERE entity_id = 1 AND id = ?",
                posted, credit);
        var balances = accounting.trialBalance(VIEWER, 1, DATE);
        assertThrows(IllegalArgumentException.class, () -> receivables.postCreditNote(ADMIN, 1, credit));
        assertEquals("DRAFT", jdbc.queryForObject("SELECT status FROM receivables_credit_note WHERE id = ?",
                String.class, credit));
        assertEquals(new BigDecimal("100.00"), receivables.invoice(VIEWER, 1, posted).openBalance());
        assertEquals(balances, accounting.trialBalance(VIEWER, 1, DATE));
    }

    /** Ordinary credit behaviour for other source types is unchanged. */
    @Test
    void ordinaryCreditNotesStillWork() {
        long manual = receivables.createManualInvoice(ADMIN, 1, "DSP-ORD-" + suffix, "DSP-ORD-KEY-" + suffix,
                accountId, "EUR", DATE, "DE", List.of(new ManualInvoiceLineRequest(null, "Service", BigDecimal.ONE,
                        new BigDecimal("100.00"), vat0)));
        receivables.postInvoice(ADMIN, 1, manual);
        long credit = receivables.createCreditNote(ADMIN, 1, "DSP-ORDC-" + suffix, "DSP-ORDC-KEY-" + suffix,
                manual, DATE, List.of(new ReceivableCreditLineRequest(1, BigDecimal.ONE)));
        receivables.postCreditNote(ADMIN, 1, credit);
        assertEquals(new BigDecimal("0.00"), receivables.invoice(VIEWER, 1, manual).openBalance());
    }

    /** Another entity cannot see or claim the disposal; keys are entity-local. */
    @Test
    void entityIsolation() {
        long id = create("ISO", disposalId, "SALE", "100.00", vat0);
        platform.createLegalEntity(ADMIN, "DSP-ENT-" + suffix, "Disposal entity " + suffix, "EUR");
        long other = jdbc.queryForObject("SELECT id FROM legal_entity WHERE code = ?", Long.class,
                "DSP-ENT-" + suffix);
        assertThrows(IllegalArgumentException.class, () -> receivables.assetDisposalReceivable(ADMIN, other, id));
        assertThrows(IllegalArgumentException.class,
                () -> receivables.assetDisposalReceivableForDisposal(ADMIN, other, disposalId));
        assertThrows(IllegalArgumentException.class, () -> receivables.postAssetDisposalReceivable(ADMIN, other, id));
    }

    /** A closed accounting period rejects posting and leaves the draft untouched. */
    @Test
    void closedPeriodRejectsPosting() {
        String name = "FYC-" + suffix;
        platform.createFiscalPeriod(ADMIN, 1, name, LocalDate.of(2028, 1, 1), LocalDate.of(2028, 12, 31));
        long periodId = platform.fiscalPeriods(ADMIN, 1).stream().filter(p -> p.name().equals(name))
                .findFirst().orElseThrow().id();
        long id = receivables.createAssetDisposalReceivable(ADMIN, 1, "DSP-CP-" + suffix, "DSP-CP-KEY-" + suffix,
                disposalId, "SALE", accountId, new BigDecimal("100.00"), "EUR", LocalDate.of(2028, 3, 1), vat0);
        platform.closeFiscalPeriod(ADMIN, 1, periodId);
        assertThrows(RuntimeException.class, () -> receivables.postAssetDisposalReceivable(ADMIN, 1, id));
        assertEquals(AssetDisposalReceivableStatus.DRAFT, receivables.assetDisposalReceivable(VIEWER, 1, id).status());
        assertTrue(receivables.invoice(VIEWER, 1, id).journalId() == null);
    }
}
