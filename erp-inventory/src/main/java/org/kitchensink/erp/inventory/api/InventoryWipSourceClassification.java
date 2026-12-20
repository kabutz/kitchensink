// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

/** Trusted classification of an issued Inventory line for WIP disposition. */
public enum InventoryWipSourceClassification {
    /** A verified Workflow source link associates this line with a production run. */
    LINKED,
    /** Inventory created this line as an ordinary issue with no WIP association. */
    VERIFIED_UNLINKED,
    /** Inventory or Workflow cannot prove whether this line is linked. */
    UNKNOWN
}