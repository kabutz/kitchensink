// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

import java.util.List;

/**
 * One bounded page of matching CRM accounts.
 *
 * @param entries account results on this page, copied into an immutable list
 * @param hasNext whether another page is available for the same search
 */
public record CrmAccountPage(List<CrmAccount> entries, boolean hasNext) {
    /** Copies entries so the page cannot be modified by its caller. */
    public CrmAccountPage {
        entries = List.copyOf(entries);
    }
}
