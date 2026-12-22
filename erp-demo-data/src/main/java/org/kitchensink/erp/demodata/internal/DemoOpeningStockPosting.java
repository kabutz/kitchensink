// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingAccount;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLine;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryPage;
import org.kitchensink.erp.inventory.api.InventoryReceipt;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.platform.api.PlatformService;

/** Posts the exact values of demo stock receipts as idempotent Accounting opening balances. */
final class DemoOpeningStockPosting {
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);
    private static final String OPENING_EQUITY_CODE = "3000";

    private DemoOpeningStockPosting() {}

    /** Posts every matching receipt through its own source reference and physical receipt date.
     * @param actor administrator performing the demo seed
     * @param entityId owning demo entity
     * @param referencePrefix stable receipt-reference prefix for one seed part
     * @param inventory owner of posted receipt and movement snapshots
     * @param accounting owner of opening-balance journals and mapped accounts
     * @param platform owner of the functional currency
     * @return the number of receipts posted
     */
    static int postReceipts(Actor actor, long entityId, String referencePrefix, InventoryService inventory,
                           AccountingService accounting, PlatformService platform) {
        List<InventoryReceipt> receipts = new ArrayList<>();
        for (int page = 0; ; page++) {
            InventoryPage<InventoryReceipt> result = inventory.searchReceipts(actor, entityId,
                    referencePrefix, null, page, 100);
            receipts.addAll(result.entries().stream()
                    .filter(receipt -> receipt.reference().startsWith(referencePrefix)).toList());
            if (!result.hasNext()) break;
        }
        if (receipts.isEmpty()) {
            throw new IllegalStateException("No physical opening-stock receipts match " + referencePrefix + ".");
        }
        for (InventoryReceipt receipt : receipts) {
            post(actor, entityId, receipt.id(), inventory, accounting, platform);
        }
        return receipts.size();
    }

    /** Posts one posted Inventory receipt's exact movement value to Inventory and opening equity.
     * The journal source is {@code OPENING}, keyed by the stable receipt reference and dated on the receipt itself.
     * @param actor administrator performing the demo seed
     * @param entityId owning demo entity
     * @param receiptId posted Inventory receipt
     * @param inventory owner of the receipt and exact movement value
     * @param accounting owner of opening-balance journals and mapped accounts
     * @param platform owner of the functional currency
     */
    static void post(Actor actor, long entityId, long receiptId, InventoryService inventory,
                     AccountingService accounting, PlatformService platform) {
        InventoryReceipt receipt = inventory.receipt(actor, entityId, receiptId);
        if (!"POSTED".equals(receipt.status())) {
            throw new IllegalArgumentException("Only posted Inventory receipts can establish demo opening stock.");
        }
        InventoryMovement movement = receiptMovement(actor, entityId, receipt, inventory);
        BigDecimal value = movement.lines().stream().map(line -> line.extendedCost())
                .reduce(ZERO, BigDecimal::add);
        if (value.signum() <= 0) {
            throw new IllegalArgumentException("Opening stock receipt must have a positive functional value.");
        }
        AccountingAccount inventoryAccount = accounting.requireMappedAccount(actor, entityId, AccountRole.INVENTORY);
        if (inventoryAccount.type() != AccountType.ASSET || !inventoryAccount.active()) {
            throw new IllegalStateException("The mapped Inventory account must be an active asset.");
        }
        AccountingAccount openingEquity = accounting.accounts(actor, entityId, true).stream()
                .filter(account -> OPENING_EQUITY_CODE.equals(account.code())
                        && account.type() == AccountType.EQUITY)
                .findFirst().orElseThrow(() -> new IllegalStateException("Demo opening equity account is missing."));
        String receiptKey = Long.toString(receipt.id(), 36).toUpperCase(Locale.ROOT);
        String reference = "OS" + receiptKey;
        String sourceReference = "STK" + receiptKey;
        if (reference.length() > 20 || sourceReference.length() > 20) {
            throw new IllegalArgumentException("Opening-stock receipt reference exceeds Accounting limits.");
        }
        long journalId = accounting.postOpeningBalances(actor, entityId, reference, sourceReference,
                receipt.receiptDate(), "Opening stock from " + receipt.reference(), List.of(
                        new JournalLineRequest(inventoryAccount.id(), value, ZERO, null,
                                "Opening stock receipt " + receipt.reference()),
                        new JournalLineRequest(openingEquity.id(), ZERO, value, null,
                                "Opening stock receipt " + receipt.reference())));
        JournalEntry journal = accounting.journal(actor, entityId, journalId);
        if (journal.entityId() != entityId || !reference.equals(journal.reference())
                || !"OPENING".equals(journal.sourceType()) || !sourceReference.equals(journal.sourceReference())
                || !receipt.receiptDate().equals(journal.journalDate())
                || !platform.legalEntity(actor, entityId).currency().equals(journal.currency())
                || journal.status() != JournalStatus.POSTED || journal.lines().size() != 2) {
            throw new IllegalStateException("Accounting opening journal does not match the posted stock receipt.");
        }
        JournalLine inventoryDebit = journal.lines().stream()
                .filter(line -> line.accountId() == inventoryAccount.id()).findFirst()
                .orElseThrow(() -> new IllegalStateException("Opening stock journal has no Inventory debit."));
        JournalLine equityCredit = journal.lines().stream()
                .filter(line -> line.accountId() == openingEquity.id()).findFirst()
                .orElseThrow(() -> new IllegalStateException("Opening stock journal has no equity credit."));
        if (inventoryDebit.debit().compareTo(value) != 0 || inventoryDebit.credit().signum() != 0
                || equityCredit.debit().signum() != 0 || equityCredit.credit().compareTo(value) != 0) {
            throw new IllegalStateException("Opening stock journal does not balance to the receipt movement value.");
        }
    }

    private static InventoryMovement receiptMovement(Actor actor, long entityId, InventoryReceipt receipt,
                                                      InventoryService inventory) {
        InventoryPage<InventoryMovement> result = inventory.searchMovements(actor, entityId,
                receipt.reference(), 0, 100);
        List<InventoryMovement> matches = result.entries().stream()
                .filter(movement -> "RECEIPT".equals(movement.sourceType())
                        && Long.toString(receipt.id()).equals(movement.sourceReference()))
                .toList();
        if (matches.size() != 1 || result.hasNext()) {
            throw new IllegalArgumentException("Posted receipt must have one exact Inventory source movement.");
        }
        InventoryMovement movement = matches.getFirst();
        if (movement.entityId() != entityId || !receipt.reference().equals(movement.reference())
                || !receipt.receiptDate().equals(movement.movementDate()) || !"POSTED".equals(movement.status())
                || movement.lines().isEmpty()
                || movement.lines().stream().anyMatch(line -> line.extendedCost().signum() < 0)) {
            throw new IllegalArgumentException("Inventory movement does not match the posted receipt snapshot.");
        }
        return movement;
    }
}