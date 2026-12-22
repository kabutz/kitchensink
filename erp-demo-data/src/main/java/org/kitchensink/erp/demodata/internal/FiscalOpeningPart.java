// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;

/** Creates open periods and balanced cash and Inventory opening journals through public APIs (REQ-0002-R12/R13). */
public final class FiscalOpeningPart implements DemoPart {
    /** Fictional opening cash in hand in each entity's functional currency; opening equity offsets it. */
    private static final BigDecimal OPENING_CASH_IN_HAND = new BigDecimal("100000.00");
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final PlatformService platform;
    private final AccountingService accounting;
    private final InventoryService inventory;
    private final String companyCode;

    /**
     * Captures the public Platform, Accounting and Inventory operations for one demo company.
     * @param platform creates entity-owned fiscal periods
     * @param accounting creates accounts, maps receipt roles and posts the opening balance
     * @param inventory reads the posted opening receipts and their exact movement values
     * @param companyCode stable demo-entity code
     */
    public FiscalOpeningPart(PlatformService platform, AccountingService accounting,
                             InventoryService inventory, String companyCode) {
        this.platform = platform;
        this.accounting = accounting;
        this.inventory = inventory;
        this.companyCode = companyCode;
    }

    /** {@inheritDoc} */
    @Override
    public String key() {
        return "FISCAL-OPEN-" + companyCode;
    }

    /** {@inheritDoc} */
    @Override
    public String title() {
        return "Fiscal periods and opening balances for " + companyCode;
    }

    /** {@inheritDoc} */
    @Override
    public DemoCounts load(DemoLoadContext context) {
        Actor actor = context.actor();
        LegalEntity entity = platform.legalEntities(actor).stream().filter(candidate -> candidate.code().equals(companyCode))
                .findFirst().orElseThrow(() -> new IllegalStateException("Demo entity does not exist: " + companyCode));
        LocalDate startsOn = context.historyStartsOn();
        int periods = createMonthlyPeriods(actor, entity.id(), startsOn, context.endDate());
        long cash = accounting.createAccount(actor, entity.id(), "1000", "Cash in hand", AccountType.ASSET, null);
        long inventoryAccount = accounting.createAccount(actor, entity.id(), "1200", "Inventory",
                AccountType.ASSET, null);
        long receiptAccrual = accounting.createAccount(actor, entity.id(), "2300", "Receipt accrual",
                AccountType.LIABILITY, null);
        long equity = accounting.createAccount(actor, entity.id(), "3000", "Opening equity", AccountType.EQUITY, null);
        accounting.mapAccount(actor, entity.id(), AccountRole.INVENTORY, inventoryAccount);
        accounting.mapAccount(actor, entity.id(), AccountRole.RECEIPT_ACCRUAL, receiptAccrual);
        int openingStockReceipts = DemoOpeningStockPosting.postReceipts(actor, entity.id(), "DEMO-OPEN-",
                inventory, accounting, platform);
        String reference = "OPEN-" + companyCode.substring("DEMO-".length());
        accounting.postOpeningBalances(actor, entity.id(), reference, "DEMO-OPENING-" + companyCode,
                startsOn, "Opening cash in hand and equity", List.of(
                        new JournalLineRequest(cash, OPENING_CASH_IN_HAND, ZERO, null, "Opening cash in hand"),
                        new JournalLineRequest(equity, ZERO, OPENING_CASH_IN_HAND, null, "Opening equity")));
        return new DemoCounts(0, 0, 0, 0, 0, 0, 0, 0, periods + 7 + openingStockReceipts);
    }

    /**
     * Creates contiguous, inclusive calendar-month posting periods within the requested history window.
     * @param actor administrator creating the periods
     * @param entityId owning legal entity
     * @param startsOn first day of the history
     * @param endsOn last day of the history
     * @return number of periods created
     */
    private int createMonthlyPeriods(Actor actor, long entityId, LocalDate startsOn, LocalDate endsOn) {
        int count = 0;
        YearMonth month = YearMonth.from(startsOn);
        while (!month.atDay(1).isAfter(endsOn)) {
            LocalDate periodStart = month.atDay(1).isBefore(startsOn) ? startsOn : month.atDay(1);
            LocalDate periodEnd = month.atEndOfMonth().isAfter(endsOn) ? endsOn : month.atEndOfMonth();
            platform.createFiscalPeriod(actor, entityId, "DEMO-" + month, periodStart, periodEnd);
            month = month.plusMonths(1);
            count++;
        }
        return count;
    }
}