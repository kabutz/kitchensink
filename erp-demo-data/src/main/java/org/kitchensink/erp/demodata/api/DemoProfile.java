// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.api;
/** Explicit volume selection; transactional history is a curated scenario set. */
public enum DemoProfile {
    /** Interactive master dataset: 1,200 products, 800 customers, 60 suppliers. */
    SMALL,
    /** Standard master dataset: 12,000 products, 8,000 customers, 600 suppliers. */
    STANDARD,
    /** Optional stress dataset: five times the Standard master-record volume. */
    LARGE
}
