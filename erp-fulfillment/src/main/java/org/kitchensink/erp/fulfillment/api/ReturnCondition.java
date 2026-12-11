// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

/** Inspection result for a received return line. */
public enum ReturnCondition {
    /** Awaiting inspection. */
    PENDING,
    /** Inspected and suitable for Inventory restock. */
    RESTOCKABLE,
    /** Damaged; remains quarantined until the disposition is posted. */
    DAMAGED
}
