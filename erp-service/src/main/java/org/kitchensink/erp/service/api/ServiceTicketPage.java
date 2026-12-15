// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.util.List;
import java.util.Objects;

/** Bounded immutable entity-scoped page of service tickets.
 *
 * @param entries selected tickets
 * @param page zero-based page index
 * @param size requested page size
 * @param hasNext whether another page exists
 */
public record ServiceTicketPage(List<ServiceTicket> entries, int page, int size, boolean hasNext) {
    /** Copies entries and validates page metadata. */
    public ServiceTicketPage {
        Objects.requireNonNull(entries, "entries");
        entries = List.copyOf(entries);
        if (page < 0 || page > 1000 || size < 1 || size > 100 || entries.size() > size) {
            throw new IllegalArgumentException("Service ticket page is outside its supported bounds");
        }
    }
}