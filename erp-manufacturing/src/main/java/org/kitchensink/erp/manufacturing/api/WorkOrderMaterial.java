// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.util.Objects;

/** One path-level gross component requirement frozen into a work-order draft.
 *
 * @param lineNumber stable order within the work-order material snapshot
 * @param component component occurrence, including Catalog SKU, quantity and BOM lineage paths
 */
public record WorkOrderMaterial(int lineNumber, ExplodedComponent component) {
    /** Creates a validated immutable material snapshot line. */
    public WorkOrderMaterial {
        Objects.requireNonNull(component, "component");
        if (lineNumber < 1) {
            throw new IllegalArgumentException("Work-order material line number must be positive");
        }
    }
}