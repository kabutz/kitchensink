<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Fulfillment replay field boundaries

AI-generated educational example. Not production software.

PROPOSED unchanged public operations in
`org.kitchensink.erp.fulfillment.api.FulfillmentService`:
`createShipment(Actor,long,String,long,String,String,String,String,String) -> long`,
`recordTrackingEvent(Actor,long,long,String,TrackingEventType,Instant,String,String,String) -> long`,
`resolveException(Actor,long,long,ExceptionResolution,String) -> void`.

FUL-IDEM-03: shipment reference and carrier event ID are entity-scoped request keys.
Their persisted hash remains compatible, but a hash match is insufficient: compare
all persisted free-text request fields independently. A literal vertical bar is
valid text, not a way to move content between fields and replay a different request.
For example recipient 'A|B'/address 'C' differs from recipient 'A'/address 'B|C';
detail 'Left|A'/recipient 'B' differs from detail 'Left'/recipient 'A|B'. Exact
normalized retries retain the original ID, snapshot and audit/history; changed field
boundaries reject without effect, even when the previous concatenation hashed alike.
Numeric identities, type/time and existing hash checks remain. No hash rewrite,
new schema, foreign table write, dependency edge or journal effect.

FUL-EXCEPTION-02: resolution accepts notes up to 240 characters. History preserves
those notes verbatim; structured exception.resolution stores REDELIVER or RETURN
separately. Do not silently truncate or exceed the history bound with a prefix.
Role/entity checks, legal state, local transaction/lock and exact terminal retry
semantics remain. Verify real DB snapshots, no extra stock effects and max-length
resolution recovery, with the actual public operations.
