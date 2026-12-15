<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Return inspection note boundary

AI-generated educational example. Not production software.

PROPOSED correction to unchanged
`org.kitchensink.erp.fulfillment.api.FulfillmentService.inspectReturnLine(Actor,
long entityId,long returnId,int lineNumber,ReturnCondition,String notes) -> void`.

FF-RETURN-03: normalized inspection notes of 1–240 characters must fit both the
line snapshot and return history. Store the accepted note verbatim in history;
lineNumber, condition and notes remain in the structured return-line snapshot,
and audit identifies the inspected line. No truncation or historical rewrite.
241-character notes reject without classifying a line or releasing quarantine.
Exact inspection retries before/after disposition retain history and stock effects;
changed notes/condition still reject. Inspection alone never creates stock or a
journal; restock/scrap remains the existing separate disposition operation.

Existing entity lock/REQUIRED transaction, actor/entity requirements and line/state
eligibility remain unchanged. No schema, migration, public signature, module edge,
accounting or UI endpoint change. Verify valid maximum notes on RESTOCKABLE and
DAMAGED partial receipts, overflow rejection, immutable classification, retry,
quarantine availability, disposition cost/quantity and real detail-page rendering.
