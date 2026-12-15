// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.util.Objects;

/** Idempotent append-only work note for an existing ticket.
 *
 * @param requestKey stable per-ticket note key
 * @param note immutable note text
 */
public record ServiceTicketWorkNoteRequest(String requestKey, String note) {
    /** Normalizes key and note and enforces bounded non-empty values. */
    public ServiceTicketWorkNoteRequest {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(note, "note");
        requestKey = requestKey.strip();
        note = note.strip();
        if (!requestKey.matches("[A-Za-z0-9][A-Za-z0-9._/-]{0,79}")
                || note.isEmpty() || note.length() > 2000) {
            throw new IllegalArgumentException("Service ticket work note is invalid");
        }
    }
}