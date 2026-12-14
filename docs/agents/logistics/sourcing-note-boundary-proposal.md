<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Sourcing decision note boundaries

AI-generated educational example. Not production software.

PROPOSED correction to unchanged `org.kitchensink.erp.procurement.api.ProcurementService`
`closeRequestForQuote(Actor,long,long,String) -> void` and
`selectBid(Actor,long,long,long,String) -> SourcingDecision`.

PROC-SOURCE-02: each operation accepts a normalized nonblank note up to 240
characters. Preserve it verbatim in RFQ history and the relevant bid history;
structured status/type already identifies CLOSED/NOT_SELECTED/SELECTED. Closure
must update all still-submitted bids atomically; award must preserve decision and
selected/losing states atomically. No concatenated explanatory prefix may cause a
valid note to fail after these writes start. No truncation or historical rewrite.
241-character input still rejects with no effect. Existing closed-RFQ retry behavior
and award state eligibility remain unchanged (award is not made idempotent here).

Entity/role checks and existing REQUIRED transaction/entity lock remain. No schema,
migration, public signature, module edge, journal, stock or shared UI change.
Tests: max and max+one boundaries with actual bids, unchanged state/history on
rejection, full accepted snapshots, award totals/PO snapshot, closure retries and
no Inventory movement. Proposal remains pending external owner acceptance.
