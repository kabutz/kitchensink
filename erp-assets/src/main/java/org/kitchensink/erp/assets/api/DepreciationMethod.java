// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

/** Supported deterministic asset depreciation formulas. */
public enum DepreciationMethod {
    /** Equal depreciable-base installments, prorated for partial months. */
    STRAIGHT_LINE,
    /** Opening carrying value times an explicit annual rate, prorated for partial months. */
    DECLINING_BALANCE
}