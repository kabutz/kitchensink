<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Fulfillment

AI-generated educational example. Not production software.

This module owns picking waves, parcels, shipments, simulated tracking, delivery
exceptions and quarantined customer returns. Inventory owns quantities/FIFO layers;
Sales owns order/line identity and reservation linkage. The direct business edges
remain Foundation, Platform, Catalog, Inventory and Sales. Migration V10001 lives
under META-INF/kitchensink/fulfillment/db/migration; applied schema is unchanged.

Use `/fulfillment` to create a wave from active reservations on one submitted Sales
order, release it, record picks, create a shipment/parcel, pack exact quantities,
choose a simulated carrier rate and confirm. Confirmation issues Inventory and
updates Sales in the same transaction. A split shipment selects a subset of whole
reservations; splitting an individual reservation remains pending its contract.
Only local ADMIN may mutate; reads enforce Platform entity access. No external
carrier, payment or communication service is called.

Customer returns require an approved Sales authorization. Receive partial quantities
into quarantine, inspect each line, then dispose as restockable or damaged. Pending
quarantine does not increase Inventory availability. Restock creates a bounded
Inventory return against original shipment issues; damaged stock is scrapped from
quarantine. Confirmation/disposition are physical operations and do not post COGS,
credits, tax or journals. Workflow must orchestrate future Accounting effects.

## Physical stock-effect sources

`FulfillmentService.shipmentStockEffects(actor, entityId, shipmentId)` and
`returnStockEffects(actor, entityId, returnId)` expose immutable stock effects
through Inventory's exact movement reads. Unconfirmed shipments and returns still
in quarantine/inspection have no effects. The shipment and return detail pages
show the same real quantities, signed values, currency and source event references.
These are physical results for reconciliation, not posted journals or a substitute
for Workflow fiscal-period/posting guards.

Each `FulfillmentStockEffect` includes immutable shipment/Sales-line identity,
return receipt when applicable, Inventory movement/line, original issue movement/
line, SKU/base unit/lot/serial/bin, positive physical quantity, signed stock quantity
and extended-value changes, immutable entity functional currency, business date
and `StockEffectType`. Stock-effect identity is entity + Inventory movement + line;
original issue identity is genealogy and must not be posted a second time.
Shipment effects remain negative and unchanged after returns. Resalable returns
add their captured cost; damaged returns report physical quantity but zero on-hand
and value change. Combine distinct issue and return effects for net reconciliation.
No quantity-to-cost multiplication or carrier-currency substitution occurs in reads.

Example verified in FF-STOCK-01/02: issue one unit at EUR 20 gives -1 / -20.00;
restock 0.25 gives +0.25 / +5.00; scrap another 0.25 gives 0 / 0.00 stock change.
The original issue reference remains unchanged. Reads validate document/entity
access and missing physical evidence fails explicitly rather than inventing zero.
Exact disposition retries keep their date/bin and append no effects/history;
changed date/bin or missing date fails. Confirmation uses its returned Inventory
ID directly, so unrelated higher-dated text matches cannot hide the event behind
search pagination. The regression exercises 11 such matches, partial restock/scrap,
immutable rereads, role/entity checks, changed retries and both rendered pages.

The legacy `confirmShipment(actor, entityId, shipmentId)` overload retains
Inventory's reservation-date policy. The additive
`confirmShipment(actor, entityId, shipmentId, shippedOn)` overload records the
explicit physical date through Sales and Inventory. Its `ShipmentConfirmation`
returns movement IDs in shipment-line order and reports `newlyConfirmed` only
for a transition from PACKED; exact retries and legacy-confirmed shipments
return false, and a conflicting date is rejected. Callers must require a true
result before treating confirmation as a new atomic Workflow operation. Return
values continue to use the submitted disposition date. These reads preserve
actual recorded dates; shipment confirmation time is not substituted silently.

## Split shipments, freight snapshots and tracking

Partial order shipment is performed by creating separate waves from distinct
active Sales reservations. After the first reservation is shipped, the remaining
reservation stays active for a later shipment. Splitting one Sales reservation
across shipments remains pending its owning Sales contract.

`FF-FREIGHT-01`: each simulated quote is `service base + total parcel kilograms
× rate/kg`, rounded HALF_UP to the entity currency's minor unit. At 1 kg, the
local ParcelCo Saver quote is EUR 3.45 and LocalCourier Ground is EUR 5.05.
The selected quote, currency and formula remain visible on shipment detail after
packing and dispatch. Quotes are indicative local estimates only: they do not
add a Sales charge, payable, payment or journal.

`FF-TRACKING-02`: shipment search matches tracking number before applying its
requested page, and the entity-scoped shipment detail route renders tracking
events and the selected quote even when the shipment is not on the first list
page. `FulfillmentServiceTest.splitShipmentRetainsFreightQuoteAndOffPageTracking`
commits the two-reservation partial shipment, verifies the exact quote, exercises
tracking denial/exact retry/changed-payload rejection, then reads the older
shipment from page two by tracking number and renders its detail page.

## Retry field boundaries and exception notes

FUL-IDEM-03: shipment destinations and carrier evidence compare each normalized
text field against its stored snapshot as well as the existing request hash.
Recipient `Team|Receiving` / address `Dock C` cannot replay as recipient `Team` /
address `Receiving|Dock C`. Exact retries retain the original ID, history and stock
effects, including carrier-event retries after a shipment enters EXCEPTION.
FUL-EXCEPTION-02: resolution notes accept up to 240 characters and are retained
verbatim in shipment history. The structured exception records the resolution.
The service/database tests `shipmentReplayComparesAddressFieldsIndependently` and
`trackingReplayComparesTextFieldsAndResolutionRetainsMaximumNotes` verify these
boundaries, retry recovery and no additional stock issue.

FF-RETURN-03: return inspection accepts up to 240 normalized note characters and
preserves them verbatim on the structured return line and in return history.
The line snapshot retains line number and condition; audit also identifies the
inspected line. Overflow rejects before classification and does not release
quarantine. Exact retries before or after disposition append no history/stock
change; changed notes or classification still reject. No historical text is
rewritten and inspection itself never creates a journal or physical stock effect.

`maximumInspectionNotesPreservePartialReturnEvidenceAndStock` verifies 240/241
boundaries, two 0.25-unit receipts against an approved 0.50-unit return, quarantine,
classification immutability, exact retries, actual detail-page rendering and
separate dispositions: restock at original 20.00/unit restores 5.00; damage restores
zero. Shipment effects remain unchanged. These are physical results pending the
existing Workflow/Finance accounting integration.

FF-RANGE-01: parcel measurements must fit the existing weight/dimension columns.
Gross weight is positive through 999,999,999.999 kg with exact three-place precision;
length/width/height are positive through 9,999,999,999.99 cm with exact two-place
precision. Over-range, nonpositive and excess nonzero fractional digits reject as
business validation errors before insertion/audit. No truncation, carrier call,
stock effect, schema expansion or journal is introduced. Measurement acceptance
alone does not waive later rate-result representability.

Four independent public-command cases verify each maximum, one-past, positivity/
precision and failed-reference recovery; full shipment snapshots, stock and history
remain unchanged on failure. The actual parcel form tests overflow feedback, then
accepts minimum representable measurements (0.001 kg / 0.01 cm) with the same
reference and renders the real stored parcel. Existing entity/state/uniqueness rules
and packing/confirmation ownership remain unchanged.

## Return payload validation

FF-RETURN-VALID-01: an approved Sales authorization still requires 1–25 valid,
distinct return lines. Null list or null line rejects as a business validation
error before quarantine/history/audit/stock effects. A corrected payload can reuse
the reference; exact normalized retries return the same receipt. Parametrized
service tests verify both malformed cases, unchanged stock/issue/authorization,
zero residue and valid 0.25-unit quarantined receipt recovery. No financial posting.
The disposable service-test database closes with its context, so committed rollback
and retry tests cannot leave return records for later test methods.

## Public warehouse operation boundary tests

| Rules | Verified behavior | Test |
| --- | --- | --- |
| FF-WAVE-VALID-01 | Null/duplicate/oversized/missing reservation selections roll back; exact retries, short/over picks and partial-wave cancellation preserve active reservations | waveSelectionAndPickingBoundariesPreserveReservations |
| FF-WAVE-CANCEL-01 | Open-wave cancellation releases Sales and Inventory reservations once; entity-scoped history/audit is stable on retry, and late wave cancellation leaves packed/in-transit shipment history unchanged | waveCancellationIsEntityScopedIdempotentAndPreservesShipmentHistory |
| FF-PACK-VALID-01 | 0.4 + 0.6 units split across parcels; remove/correct/repack, quote weight retries, overpack refusal and frozen packing preserve stock | parcelContentCorrectionAndRateWeightRetriesPreservePhysicalStock |
| FF-TRACK-VALID-01 | Manual exception resolution, invalid/missing delivery proof, exact delivery retries preserve one physical issue | manualExceptionAndDeliveryValidationPreserveShipmentIssue |
| FF-FREIGHT-01 / FF-TRACKING-02 | Exact selected quote remains visible after dispatch; split reservations preserve remaining quantity; tracking search finds an older shipment off-page | splitShipmentRetainsFreightQuoteAndOffPageTracking |
| FF-RETURN-VALID-02 | Malformed return payloads, immutable inspection and changed disposition retries preserve original issue genealogy; 0.25 restock restores EUR 5.00 | returnPayloadInspectionAndDispositionBoundariesPreserveGenealogy |

These methods use committed service transactions and disposable contexts so rollback,
retry and physical conservation are observable through public reads. Carrier rates
are local simulation. Packing and tracking do not consume stock; confirmation does.
Return disposition records physical effects; financial orchestration remains pending.

## Delivered lot/serial evidence snapshots

`openDeliveredEvidenceSnapshot(actor, entityId, asOf)` opens an entity-bound
cursor with an inclusive persisted/carrier event cutoff and the highest
tracking-event ID visible under the entity lock. Pass its token to
`searchDeliveredEvidence(actor, entityId, skuId, batchCode, serialCode, token,
page, size)` for every page. Each request rechecks Platform access and validates
the exact Inventory identity through its public trace API; malformed or
foreign-entity tokens, missing stock identities and invalid bounds fail
explicitly. Tokens are stateless cursors, not access credentials.

Only a current `DELIVERED` shipment line with an immutable Inventory issue
allocation, matching persisted `DELIVERED` tracking event and matching delivery
proof can appear. Confirmation, transit or recipient text alone is not delivery
evidence. Inventory movement and Sales order/line links are revalidated through
their public services. Customer account ID/name come from the Sales order
snapshot; `recipientName` and `proofReference` remain separate delivery evidence.
LOT uses its exact batch code and no serial; SERIAL requires the exact serial in
both identity fields; BULK `@BULK` is `UNTRACEABLE`. A later return does not erase
the historical delivery row; inspect Inventory movement evidence for linked
return/reversal events.

Pages are stable by tracking-event ID descending, shipment ID descending, then
shipment line and movement line, and include exact total, `hasNext`, snapshot
metadata and completeness. `COMPLETE` with total zero means no delivered match;
`INCOMPLETE` means the exact total exceeds the 1,001-page bound, even if the last
allowed page has `hasNext=false`. An Inventory identity with no movement evidence
is `UNAVAILABLE`. Page sizes are 1–100 and page numbers 0–1000; no schema change
or migration is required.

`FUL-DELIVERY-EVIDENCE-01` / `FulfillmentServiceTest.deliveredEvidenceRequiresProofAndPreservesBackdatedSnapshotPages`
verifies delivered-only filtering, lot and serial identity, Sales/Inventory
lineage, account versus recipient, complete empty results, bulk untraceability,
entity/token errors and unchanged pages when a backdated proof arrives after the
snapshot.

## Public paging and entity read bounds

FF-READ-VALID-01: wave, shipment, return and exception searches accept a nonnegative
page with offset `page × size` no greater than Integer.MAX_VALUE and size 1–100.
Next-page detection uses `(page + 1L) × size < total`; page Integer.MAX_VALUE at
size 1 returns an empty page with hasNext=false. Text searches remain literal and
accept up to 80 characters (null means no text filter); exception search has no
text filter. Existing ordering and lifecycle filters are unchanged.

Four independent public API cases cover real document counts, ordinary and maximum
offsets, rejected oversized offsets, literal filters, revoked-viewer entity access,
immutable detail/history/effect reads, and original shipment trace while returns
remain quarantined. Additional eligibility cases reject a draft Sales order,
invalid country/exception codes and changed return-receipt retry; normal transit
and carrier exception resolution preserve the original issue. No stock or journal
behavior is changed by the paging correction.
