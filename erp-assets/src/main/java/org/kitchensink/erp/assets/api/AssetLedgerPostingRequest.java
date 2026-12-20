// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

/** Stable identity of an already posted event whose evidence is recorded by Assets.
 * @param eventType supported fixed-asset event
 * @param eventSourceType stable source type
 * @param eventSourceReference stable source reference
 * @param workflowPostingId positive Workflow posting identifier
 * @param journalId positive, already-posted Accounting journal identifier
 * @param proceedsReceivableId opaque positive Receivables identifier for positive-proceeds disposals; otherwise null
 */
public record AssetLedgerPostingRequest(AssetLedgerPostingEventType eventType,
                                        String eventSourceType,
                                        String eventSourceReference,
                                        long workflowPostingId,
                                        long journalId,
                                        Long proceedsReceivableId) {
    /** Creates a request without disposal receivable evidence for existing callers. */
    public AssetLedgerPostingRequest(AssetLedgerPostingEventType eventType, String eventSourceType,
                                    String eventSourceReference, long workflowPostingId, long journalId) {
        this(eventType, eventSourceType, eventSourceReference, workflowPostingId, journalId, null);
    }
}