<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Fulfillment return payload validation

AI-generated educational example. Not production software.

PROPOSED correction to unchanged FulfillmentService.receiveReturn(Actor,long,
String,long,List<ReturnLineRequest>) -> long. FF-RETURN-VALID-01: an approved Sales
return requires a non-null list of 1–25 non-null lines identifying positive Sales
line numbers, positive exact quantities and distinct authorized lines. Null list
or null line must raise IllegalArgumentException rather than NullPointerException.
Validate before receipt/history/audit/quarantine or stock effects. Corrected payload
may reuse the failed reference. Existing actor/entity/authorization checks, partial
allowance, hash/identity, REQUIRED transaction and Inventory disposition stay intact.
No signature, migration, registration, journal or accounting-state change.

Test both null cases, other malformed payloads, immutable approved authorization,
no audit/receipt/stock residue, valid same-reference receipt, quarantine/inspection
and disposition retries. External owner acceptance remains pending.
