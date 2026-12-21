<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Restricted service-ticket loader contract — PROPOSED

AI-generated educational example. Not production software.

- **Work package:** KS-REQ0002-17 / issue #1160. Parent #819; REQ-0002-R2, R12 and R14.
- **Status:** **PROPOSED, documentation only.** This file adds no application API, migration, seed content, or behavior.
- **Evidence baseline:** `origin/master` `1f7874464a46c273180236684e2effcb5e74ed08`.

## Decision

Add an explicit-date Service entry point for the Demo Data module only. Keep the existing `ServiceTicketService`, parts, authorization and billable-work APIs, their ordinary behavior, and all Service HTTP routes available without date overrides. The loader entry point is not a controller API and must not be injected into `ServiceTicketController` or exposed through an MVC mapping.

Illustrative public contract package: `org.kitchensink.erp.service.loader`, qualified-exported by Service only to `org.kitchensink.erp.demodata`. Keep its implementation inside Service's non-exported implementation packages. `erp-demo-data` calls the contract from its ordered seed part; Service has no dependency on Demo Data. A qualified JPMS export restricts ordinary named-module source dependencies, but is not a security boundary against code already running inside the Service module or reflective access. Every loader write must therefore independently check `Actor.Role.ADMIN` and `PlatformService` entity access before any mutation; do not rely only on `DemoDataService.seed` authorization.

Illustrative signatures (not an API availability claim):

```java
public interface ServiceTicketLoaderService {
    ServiceTicket openTicketAsOf(Actor actor, long entityId, ServiceTicketOpenRequest request,
                                 LocalDate openedOn);

    ServiceTicket transitionAsOf(Actor actor, long entityId, long ticketId,
                                 ServiceTicketTransitionRequest request, LocalDate businessDate);

    ServiceTicket addWorkNoteAsOf(Actor actor, long entityId, long ticketId,
                                  ServiceTicketWorkNoteRequest request, LocalDate businessDate);

    ServicePartConsumption consumePartsAsOf(Actor actor, long entityId, long ticketId,
                                            ServicePartConsumptionRequest request);

    ServiceBillableWork recordCompletionAsOf(Actor actor, long entityId, long ticketId,
                                             ServiceBillableWorkRequest request, LocalDate performedOn);
}
```

These are loader-only operations over existing Service concepts, not direct persistence hooks or generic date setters. They must share the ordinary services' validation, entity locks, transactions, authorization, idempotency, state guards and Inventory delegation. In particular, as-of parts consumption must preserve the existing rule that the ticket moves to `IN_PROGRESS` only after Inventory successfully issues the parts; its automatic `START_WORK`/`RESUME_WORK` event uses the supplied `consumedOn` as its business date. Completion with parts still requires persisted billable-work evidence linked to a posted Inventory issue. The existing charge-authorization API already accepts `effectiveOn`; the loader may use that API with the same ADMIN/entity checks and actual approval timestamp, without inventing a second authorization path.

## Business dates and real audit time

The contract controls dates for newly loaded business records; it does not reconstruct the entire system as it existed on those dates. `DemoLoadContext.historyStartsOn()` and `endDate()` bound the loader's 24-month transaction history. The Demo Data part must reject completed business dates outside that inclusive range or after `endDate`; Service independently rejects a supplied as-of date later than the current date in the applicable business-hours zone. `openTicketAsOf` uses the `BusinessHoursCalendar` supplied in the request, while later writes use the calendar zone stored with the ticket. Service does not receive the run's `endDate`, so the Demo Data part owns that additional upper bound. Dates for one ticket's events are on or after `openedOn` and nondecreasing by event order. Exact retries use the original business date; reusing a request key with a different date is a changed request and fails.

| Record or operation | Business-date meaning | Existing timestamp / boundary |
| --- | --- | --- |
| Open ticket | `openedOn`, already stored on `service_ticket`; also the `OPENED` event's business date. Warranty eligibility is evaluated for this date. | `openedAt` remains the actual opening instant. Today, `openTicket` derives `openedOn` from `openedAt` in the supplied calendar zone. |
| State change and work note | New `businessDate` on each ticket-history event, including `START_WORK`, wait/resume, cancellation, reopen, work notes, and either completion path. The automatic parts-triggered transition uses `consumedOn`. | `occurredAt` remains the actual event instant. Do not turn a business date into midnight UTC or replace the event timestamp. |
| Inventory parts issue | `ServicePartConsumptionRequest.consumedOn`, already persisted and passed to `InventoryService.issue` as the Inventory movement date. | Service `recordedAt`, Inventory recording time and Platform audit time remain actual recording times. Preserve Inventory ownership of stock and cost. |
| Charge authorization | Existing `effectiveOn` and per-line `rateEffectiveOn` remain the authorization and evidenced-rate dates. They are not timestamps and are not changed by this proposal. | `approvedAt` and Platform audit time remain actual approval/recording times. |
| Completed labor and parts evidence | Add a separate `performedOn` business date to a billable-work source; its completion event uses the same date. All lines in one source share this date because current work lines have quantities but no individual work dates. | `completedAt` remains the actual time the source was recorded. `invoiceDate` remains its existing, separate billing date; it is not a substitute for when work was performed and Service still creates no invoice or journal. |

Business dates for ticket open, events, part issues, authorizations and completed work must be supplied or derived using the same ticket calendar-zone convention; every completed transaction date must be no later than the Demo Data `endDate`. Ordinary Service calls keep their existing signatures and current-date behavior. After adding date evidence, ordinary writes may record today's business date in that ticket zone while preserving their current timestamp and validation behavior. Existing planned/future work is not added here; REQ-0002-R2 permits scheduled dates after the run end date, but this proposal concerns completed events only.

The date controls do **not** make master-data snapshots historical. The installed-asset lineage and customer/SKU snapshots, the active skill mapping selected at ticket opening, SLA/calendar evidence, and any source records are still resolved by existing Service APIs at load time. Warranty is evaluated using the requested `openedOn` against the installed-asset evidence Service already holds; this is not a historical reconstruction of prior asset, customer, skill, agreement, or policy versions. Do not claim technician time-sheet detail: current billable-work lines record labor quantities, not dated time entries. A separate `performedOn` dates one completed-work bundle only.

## Existing validation, references and retries

- `ServiceTicketOpenRequest` requires a stable entity-scoped request key, an existing Service installed asset, issue/description, an evidenced SLA policy/calendar and SLA agreement. The Service API checks ADMIN and entity access, resolves the asset snapshots, and applies warranty eligibility at opening. The loader adds `openedOn`; it does not accept caller-selected customer, shipment, serial, SKU, or ticket number.
- The ticket reference remains `SRV-<database id>`. Do not bypass identity allocation, add an alternative number series, or write ticket tables. Service part references continue to use their existing Service-owned sequence and Inventory issues continue through `InventoryService`.
- Preserve allowed lifecycle transitions and their error behavior. `COMPLETE_WITH_PARTS` remains guarded by persisted completed-work evidence; `recordCompletion` remains atomic with the completion transition and does not post a Receivables invoice. The loader does not add direct state setters, skip states, or weaken date, asset, part, authorization, pricing, entity, or stock validation.
- Opening, transition, note, parts, authorization and completed-work keys retain their existing scope and exact-retry behavior. Include each new business date in request matching/fingerprinting: same key and same content/date returns the original result, while changed content or date fails. Preserve per-part transaction rollback and Demo Data's same-profile/end-date resume semantics; do not add a competing loader retry protocol.

## Additive schema and module registration

Service already stores `service_ticket.opened_on`, `service_part_consumption.consumed_on`, authorization `effective_on`/`rate_effective_on`, and billable-work `invoice_date`. Ticket history currently stores only `occurred_at`; billable work stores `completed_at` but has no performance date. The Service migration directory currently ends at `V16010__service_ticket_skill_snapshots.sql`; append a new Service migration, tentatively `V16011__service_ticket_loader_business_dates.sql`, after rechecking the integrated head when implementation is assigned.

The migration should add `service_ticket_event.business_date DATE` and `service_billable_work.performed_on DATE`. Keep both nullable for pre-existing rows: do not infer historical business dates from `occurred_at`, `completed_at`, or `invoice_date`. New Service writes must persist their actual business date; public read records should represent legacy missing dates explicitly (for example with `Optional<LocalDate>`). Do not edit any applied V16001–V16010 migration. Ticket opening and part movement need no new date column.

`specs/00-architecture.md` allows the acyclic `demo-data -> service` dependency, but the current runtime graph, `erp-demo-data/pom.xml`, `erp-demo-data/src/main/java/module-info.java`, and `docs/module-dependencies.md` do not register it. The implementation therefore needs an `erp-service` Maven dependency and `requires org.kitchensink.erp.service`, the Service qualified export to Demo Data, and an updated direct-edge registration. There is no Service-to-Demo-Data reverse edge. Both modules are already registered in the app, so verify the app's named-module wiring and startup without adding unrelated root/app dependencies. The module dependency document also lists Service migrations only through V16007 despite integrated V16008–V16010 files; reconcile that stale migration-head entry when registering the new edge/version.

The seed part must call public Service, Inventory and other owning-module operations only; Demo Data must never write `service_*` or Inventory tables. It can create tickets only after the referenced shipped sales/fulfillment records and their Service installed assets exist. If the scenario consumes parts, ensure real same-entity stock is available through the existing seed operations. Add the ordered Service part after its required source shipments and stock fixtures, and include actual ticket counts and scenario links in the Demo Data manifest/page where that integration requires them.

## Required verification when implemented

- Named-module compilation proves Demo Data can use the qualified loader package and unrelated named modules cannot. Verify ordinary Service controllers use only ordinary APIs and no MVC route, persona action, or app UI exposes the as-of operations.
- Fixed-clock Service tests cover past `openedOn` warranty boundaries, event business-date ordering, date-before-open/reversed-order/future-date rejection, past `consumedOn` on both the Service link and Inventory movement, and `performedOn` distinct from `invoiceDate`. Capture actual-time windows for `openedAt`, event `occurredAt`, parts `recordedAt`, authorization `approvedAt`, work `completedAt`, Inventory recording and Platform audit; prove none are backdated to the business date.
- ADMIN/viewer and same-/foreign-entity cases cover every loader write before any ticket, event, authorization, billable-work, Inventory movement, or audit side effect. Existing request validation, transition guards, charge evidence, stock checks, ordinary routes and ordinary current-date behavior continue to pass.
- Exact retries of each loader command add no duplicate events, part issues, billable work or audit; changed dates under the same key fail. Cover failed part rollback/retry and the requirement that a ticket is not moved into work before Inventory issue succeeds.
- Fresh-install and upgrade tests apply the additive migration from the integrated V16010 schema, preserve legacy rows with unknown business dates as null, and verify new dates round-trip. No applied migration is modified.
- Demo Data tests use a fixed end date and verify each service event is within the 24-month window, repeated fresh seeds produce the same counts/references, and interrupted/resumed loads do not duplicate service tickets, stock movements or work sources. Verify the resulting parts/tickets are same-entity and produced through public APIs only.

## Implementation slices

1. **Service contract and persistence — Manufacturing.** Add the qualified loader API and internal as-of paths, preserve ordinary calls, add the next additive migration and cover date validation, authorization, transaction, idempotency, lifecycle, Inventory, and real-time audit semantics. Keep this slice Service-owned; do not add a reverse dependency.
2. **Demo Data integration — Integration with Service coordination.** Register the allowed Maven/JPMS edge and module graph, add an ordered deterministic part after delivered source fixtures, create Service assets/tickets/parts/work through public APIs, and update counts/scenarios and repeat/recovery tests.
3. **Independent acceptance — QA.** Verify named-module isolation, no web route, ADMIN/entity denial without side effects, exact historical dates versus real timestamps, migration upgrade/fresh parity, and end-to-end seed determinism/recovery against the exact implementation SHA.

The two implementation slices require separate authorized issues and must not be inferred from this proposal. Integration and QA review remains pending; status stays **PROPOSED** until owners accept the boundary.

## Evidence and references

Reviewed at the baseline above: [`specs/requirements/REQ-0002-realistic-demo-data.md`](../../../specs/requirements/REQ-0002-realistic-demo-data.md) (R2/R12/R14), [`specs/16-service.md`](../../../specs/16-service.md), [`specs/25-demo-data.md`](../../../specs/25-demo-data.md), and [`specs/00-architecture.md`](../../../specs/00-architecture.md). Service source includes [`ServiceTicketService`](../../../erp-service/src/main/java/org/kitchensink/erp/service/api/ServiceTicketService.java), [`JdbcServiceTicketService`](../../../erp-service/src/main/java/org/kitchensink/erp/service/internal/JdbcServiceTicketService.java), [`ServicePartConsumptionRequest`](../../../erp-service/src/main/java/org/kitchensink/erp/service/api/ServicePartConsumptionRequest.java), [`JdbcServicePartConsumptionService`](../../../erp-service/src/main/java/org/kitchensink/erp/service/internal/JdbcServicePartConsumptionService.java), [`ServiceBillableWorkRequest`](../../../erp-service/src/main/java/org/kitchensink/erp/service/api/ServiceBillableWorkRequest.java), and [`JdbcServiceBillingEvidenceService`](../../../erp-service/src/main/java/org/kitchensink/erp/service/internal/JdbcServiceBillingEvidenceService.java).

Demo Data evidence includes [`DemoDataService`](../../../erp-demo-data/src/main/java/org/kitchensink/erp/demodata/api/DemoDataService.java), [`DemoLoadContext`](../../../erp-demo-data/src/main/java/org/kitchensink/erp/demodata/internal/DemoLoadContext.java), [`JdbcDemoDataService`](../../../erp-demo-data/src/main/java/org/kitchensink/erp/demodata/internal/JdbcDemoDataService.java), [`DemoDataConfiguration`](../../../erp-demo-data/src/main/java/org/kitchensink/erp/demodata/config/DemoDataConfiguration.java), the current [`module-info.java`](../../../erp-demo-data/src/main/java/module-info.java), [`pom.xml`](../../../erp-demo-data/pom.xml), and [`module-dependencies.md`](../../module-dependencies.md).

[`restricted-quotation-loader-contract.md`](../core/restricted-quotation-loader-contract.md) and Integration reviews #849/#882 are design-review precedents, not an accepted Service contract or a dependency. In particular, #882 records a REVISE on unsupported historical pricing and an expiry-boundary compatibility conflict; this proposal makes no historical price-selection claim and requires exact date/compatibility evidence for Service.