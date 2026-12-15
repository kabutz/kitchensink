// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import java.util.List;

/**
 * A page of execution failures, newest first.
 * @param entries failure records
 * @param hasNext whether another accessible page exists
 */
public record JobExecutionFailurePage(List<JobExecutionFailure> entries, boolean hasNext) {
    /**
     * Copies the entries.
     * @param entries failure records
     * @param hasNext whether another accessible page exists
     */
    public JobExecutionFailurePage {
        entries = List.copyOf(entries);
    }
}
