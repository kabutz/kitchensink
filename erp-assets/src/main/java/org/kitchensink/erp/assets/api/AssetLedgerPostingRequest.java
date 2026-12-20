// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

/** Stable identity of an already posted event whose evidence is recorded by Assets. */
public record AssetLedgerPostingRequest(AssetLedgerPostingEventType eventType,
                                        String eventSourceType,
                                        String eventSourceReference,
                                        long workflowPostingId,
                                        long journalId) {
}