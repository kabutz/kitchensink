// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.assets.api.Asset;
import org.kitchensink.erp.assets.api.AssetLedgerStatus;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.api.AssetStatus;
import org.kitchensink.erp.assets.api.DepreciationMethod;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.PayableInvoice;
import org.kitchensink.erp.payables.api.PayableInvoiceKind;
import org.kitchensink.erp.payables.api.PayableInvoiceLine;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayableMatchStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Source and asset eligibility rules of decision #29 that are rejected before any owner write. */
class FixedAssetPostingEligibilityTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY = 7;
    private static final long INVOICE = 41;
    private static final long ASSET = 51;
    private static final LocalDate DATE = LocalDate.of(2026, 6, 10);
    private static final BigDecimal NET = new BigDecimal("1200.00");

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final PlatformService platform = mock(PlatformService.class);
    private final PayablesService payables = mock(PayablesService.class);
    private final AccountingService accounting = mock(AccountingService.class);
    private final AssetService assets = mock(AssetService.class);
    private final ReceivablesService receivables = mock(ReceivablesService.class);
    private final FixedAssetPostingWorkflowServiceImpl service = new FixedAssetPostingWorkflowServiceImpl(jdbc,
            platform, payables, accounting, assets, receivables,
            Clock.fixed(Instant.parse("2026-06-15T10:00:00Z"), ZoneOffset.UTC));

    @BeforeEach
    void ownerDefaults() {
        when(platform.legalEntity(ADMIN, ENTITY)).thenReturn(new LegalEntity(ENTITY, "FA", "Fictional entity", "EUR"));
        when(jdbc.queryForList(anyString(), eq(BigDecimal.class), any(), any(), any()))
                .thenReturn(List.of(BigDecimal.ZERO));
        when(assets.asset(ADMIN, ENTITY, ASSET)).thenReturn(asset(AssetStatus.IN_SERVICE, "EUR", NET));
    }

    @Test
    void rejectsPurchaseOrderInvoices() {
        rejects(invoice(i -> copy(i, PayableInvoiceKind.PO, i.status(), i.disputed(), i.currency(), i.entityId(),
                i.lines())));
    }

    @Test
    void rejectsDisputedInvoices() {
        rejects(invoice(i -> copy(i, i.invoiceKind(), i.status(), true, i.currency(), i.entityId(), i.lines())));
    }

    @Test
    void rejectsUnapprovedOrCancelledInvoices() {
        for (PayableInvoiceStatus status : List.of(PayableInvoiceStatus.DRAFT, PayableInvoiceStatus.PENDING_APPROVAL,
                PayableInvoiceStatus.EXCEPTION, PayableInvoiceStatus.CANCELLED)) {
            rejects(invoice(i -> copy(i, i.invoiceKind(), status, i.disputed(), i.currency(), i.entityId(),
                    i.lines())));
        }
    }

    @Test
    void rejectsForeignCurrencyAndCrossEntityInvoices() {
        rejects(invoice(i -> copy(i, i.invoiceKind(), i.status(), i.disputed(), "USD", i.entityId(), i.lines())));
        rejects(invoice(i -> copy(i, i.invoiceKind(), i.status(), i.disputed(), i.currency(), ENTITY + 1,
                i.lines())));
    }

    @Test
    void rejectsLinesWithPostedCredits() {
        rejects(invoice(i -> copy(i, i.invoiceKind(), i.status(), i.disputed(), i.currency(), i.entityId(),
                List.of(line(new BigDecimal("0.5000"))))));
    }

    @Test
    void rejectsDisposedOrForeignCurrencyAssets() {
        when(payables.invoice(ADMIN, ENTITY, INVOICE)).thenReturn(invoice(UnaryOperator.identity()));
        when(assets.asset(ADMIN, ENTITY, ASSET)).thenReturn(asset(AssetStatus.DISPOSED, "EUR", NET));
        assertRejectedWithoutWrites();
        when(assets.asset(ADMIN, ENTITY, ASSET)).thenReturn(asset(AssetStatus.IN_SERVICE, "GBP", NET));
        assertRejectedWithoutWrites();
    }

    @Test
    void rejectsViewerDisposalBeforeAnyOwnerReadOrWrite() {
        assertThrows(SecurityException.class, () -> service.postDisposal(VIEWER, ENTITY, ASSET, 61));

        verifyNoInteractions(jdbc, platform, payables, accounting, assets, receivables);
    }

    private void rejects(PayableInvoice invoice) {
        when(payables.invoice(ADMIN, ENTITY, INVOICE)).thenReturn(invoice);
        assertRejectedWithoutWrites();
    }

    private void assertRejectedWithoutWrites() {
        assertThrows(IllegalArgumentException.class, () -> service.capitalizeApExpenseLine(ADMIN, ENTITY, ASSET,
                INVOICE, 1, NET, DATE, null));
        verify(payables, never()).postInvoice(any(), anyLong(), anyLong());
        verifyNoInteractions(accounting);
        verify(assets, never()).recordLedgerPosting(any(), anyLong(), anyLong(), any());
        verify(platform, never()).recordAuditEvent(any(), anyString());
    }

    private static PayableInvoice invoice(UnaryOperator<PayableInvoice> change) {
        PayableInvoice eligible = new PayableInvoice(INVOICE, ENTITY, "AP-41", "AP-41-KEY", 3, "SUP-3", "Supplier",
                "S-41", PayableInvoiceKind.EXPENSE, null, null, PayableInvoiceStatus.APPROVED,
                PayableMatchStatus.MATCHED, false, "EUR", DATE, DATE.plusDays(30), NET, new BigDecimal("240.00"),
                new BigDecimal("1440.00"), new BigDecimal("1440.00"), null, "Equipment", null, Instant.EPOCH,
                List.of(line(BigDecimal.ZERO)));
        return change.apply(eligible);
    }

    private static PayableInvoice copy(PayableInvoice i, PayableInvoiceKind kind, PayableInvoiceStatus status,
                                       boolean disputed, String currency, long entityId,
                                       List<PayableInvoiceLine> lines) {
        return new PayableInvoice(i.id(), entityId, i.reference(), i.sourceKey(), i.supplierId(),
                i.supplierReference(), i.supplierName(), i.supplierInvoiceNumber(), kind, i.purchaseOrderId(),
                i.purchaseOrderReference(), status, i.matchStatus(), disputed, currency, i.invoiceDate(), i.dueDate(),
                i.netAmount(), i.taxAmount(), i.grossAmount(), i.openBalance(), i.journalId(), i.expenseAccountMemo(),
                i.cancelReason(), i.createdAt(), lines);
    }

    private static PayableInvoiceLine line(BigDecimal creditedQuantity) {
        return new PayableInvoiceLine(1, 0, null, null, null, null, "Workshop press", "EA", BigDecimal.ONE, NET,
                null, "STD", new BigDecimal("20"), false, NET, new BigDecimal("240.00"), new BigDecimal("1440.00"),
                PayableMatchStatus.MATCHED, null, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ONE,
                creditedQuantity);
    }

    private static Asset asset(AssetStatus status, String currency, BigDecimal cost) {
        return new Asset(ASSET, ENTITY, "AST-51", 9, "SKU-9", "Workshop press", null, "Invoice text", DATE, null,
                cost, BigDecimal.ZERO, 60, DepreciationMethod.STRAIGHT_LINE, null, currency, null, status,
                AssetLedgerStatus.NOT_POSTED, null, null, null, Instant.EPOCH);
    }
}
