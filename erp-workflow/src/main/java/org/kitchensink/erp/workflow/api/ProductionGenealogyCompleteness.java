// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

/** Completeness of an entity-scoped production genealogy snapshot. */
public enum ProductionGenealogyCompleteness {
    /** Every reachable, traceable source-to-output link was verified. */
    COMPLETE,
    /** Some reachable source evidence was missing or a configured result bound was reached. */
    INCOMPLETE,
    /** The requested identity had no physical Inventory history at the requested cutoff. */
    UNAVAILABLE,
    /** The requested source or a reachable output uses bulk stock and cannot be traced by identity. */
    UNTRACEABLE
}