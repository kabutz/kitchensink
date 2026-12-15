// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

/** Completeness of an entity-scoped delivered-evidence search. */
public enum DeliveredEvidenceCompleteness {
    /** Every matching delivered evidence row is reachable within the allowed pages. */
    COMPLETE,
    /** The matching total exceeds the page bound; the result must not be reported as exhaustive. */
    INCOMPLETE,
    /** The canonical Inventory identity has no committed physical movement evidence. */
    UNAVAILABLE,
    /** The SKU uses bulk tracking and has no lot/serial identity to trace. */
    UNTRACEABLE
}