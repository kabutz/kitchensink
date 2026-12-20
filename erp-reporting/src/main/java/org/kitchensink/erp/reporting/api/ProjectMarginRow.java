// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.util.Objects;
import org.kitchensink.erp.projects.api.Project;
import org.kitchensink.erp.projects.api.ProjectCostSummary;

/** One Projects-owned project and its unchanged management-cost estimate.
 * @param project project identity, customer snapshot and lifecycle status
 * @param costSummary non-posting estimate returned by Projects
 */
public record ProjectMarginRow(Project project, ProjectCostSummary costSummary) {
    /** Requires both published owner-module values.
     * @throws NullPointerException if either owner value is absent
     */
    public ProjectMarginRow {
        Objects.requireNonNull(project, "project");
        Objects.requireNonNull(costSummary, "costSummary");
    }
}