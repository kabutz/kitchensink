// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

/** Describes the Inventory effect of one persisted WIP disposition event. */
public enum InventoryWipDispositionOutcome {
    /** Production source allocation recorded without creating a finished-goods movement. */
    ALLOCATED,
    /** Returned material was restored to stock at its allocated source value. */
    RESTOCKED,
    /** Returned material was not restocked; source cost remains in the disposition evidence. */
    SCRAPPED
}