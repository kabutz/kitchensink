// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

/** Typed, independently paged measure basis included in a sales report result. */
public interface SalesReportSection {
    /** Identifies this section's business measure basis.
     * @return the stable section type
     */
    SalesReportSectionType type();
}