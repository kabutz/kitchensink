// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

/** Standard AR aging buckets by days past due. */
public enum AgingBucketCode {
    /** Not yet due as of the as-of date. */
    CURRENT,
    /** 1–30 days past due. */
    DAYS_1_30,
    /** 31–60 days past due. */
    DAYS_31_60,
    /** 61–90 days past due. */
    DAYS_61_90,
    /** More than 90 days past due. */
    DAYS_90_PLUS
}
