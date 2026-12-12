# Service

AI-generated educational example. Not production software.

This module contains evidence-backed installed-asset persistence, pure warranty-eligibility and business-time SLA calculations. Installed assets can be registered only from the exact serialized unit on a delivered Fulfillment shipment; Service resolves its Sales order, CRM customer, Catalog SKU and latest Inventory trace through public APIs. The operator supplies warranty dates with a cited evidence reference because Catalog does not publish a warranty term. Registration does not reserve or change stock, create a ticket, schedule a technician, estimate charges or bill.

## Installed equipment (`SRV-ASSET-01`–`SRV-ASSET-08`)

- `InstalledAssetService.registerFromDeliveredShipment` requires an administrator, an entity-owned delivered shipment, one exact `SHIPMENT_ISSUE` effect for the serial, the matching Sales line and serial-tracked Catalog SKU, and a latest Inventory trace pointing to that same movement line.
- Service derives and snapshots the CRM account, SKU and source document references. A stable entity-scoped request key is idempotent only for the same payload; `(entity, SKU, serial)` is unique. Asset terms and initial history are immutable through the public API.
- `V16001` creates the asset snapshot/history tables; `V16002` creates a Service-owned entity write-lock table so concurrent registrations serialize before retry and uniqueness checks.
- Warranty start/end dates are inclusive, and excluded issue codes and a non-empty evidence reference are persisted. Eligibility preview is informational and does not create a ticket or determine a charge.
- `/service/assets` provides entity-scoped literal search, bounded paging and an administrator registration form. `/service/assets/{id}` displays source/history snapshots and a non-posting warranty preview.
- `InstalledAssetServiceTest` covers exact lineage, inclusive dates/exclusions, duplicate/changed sequential and concurrent retries, stale/missing/non-serial source rejection, entity access, literal search/paging, rollback on audit failure, and the rendered HTTP routes.

## Warranty coverage (`SRV-WARRANTY-01`–`SRV-WARRANTY-02`)

- The installed asset snapshot carries entity, CRM customer, Catalog SKU, serial, source Sales order and source Fulfillment shipment identifiers plus inclusive start/end dates and normalized excluded issue codes.
- Ticket entity, customer, SKU and serial must all match the asset snapshot or evaluation fails with `IllegalArgumentException`.
- Coverage precedence is `NOT_YET_ACTIVE` before the start, `EXPIRED` after the inclusive end, `EXCLUDED` for an active-date issue code exclusion, and `COVERED` otherwise. This is eligibility only, not a guarantee of warranty payment or a billing decision.

## Business-time SLA (`SRV-SLA-01`–`SRV-SLA-02`)

`ServiceSlaCalculator` intersects the ticket interval with a local daily open/close window for configured weekdays, excluding holidays, and resolves dates in the configured `ZoneId`. Overnight shifts and breaks are not modeled. It preserves exact `Duration`; elapsed time equal to the SLA target is not breached, and breach begins strictly after that boundary.

Example: with Europe/Berlin hours 09:00–17:00 Monday–Friday, a ticket opened at 09:00 local and measured at 11:00 local has exactly two business hours elapsed. A two-hour target is still met at 11:00 and is breached one second later.

| Rule | Test evidence |
| --- | --- |
| SRV-ASSET-01 delivered serial and immutable lineage | `registersDeliveredSerialAndReturnsExactRetryWithoutAnotherAudit` |
| SRV-ASSET-02 changed retries and duplicate serial | `rejectsChangedRetryAndDuplicateInstalledSerial` |
| SRV-ASSET-03 source state, serial and latest physical trace | `rejectsUndeliveredMissingAndStaleOrBulkShipmentEvidence` |
| SRV-ASSET-04 entity, role, literal search and paging | `enforcesEntityRoleAndLiteralBoundedSearch` |
| SRV-ASSET-05 transactional rollback | `rollsBackAssetAndHistoryWhenAuditFails` |
| SRV-ASSET-06 invalid entity and request bounds | `rejectsSearchBoundsAndInvalidEntityIdentity` |
| SRV-ASSET-07 inconsistent source references and physical trace | `rejectsInconsistentSalesCrmAndInventoryLineage` |
| SRV-ASSET-08 concurrent identical registration | `concurrentIdenticalRequestsProduceOneInstalledAsset` |
| SRV-ASSET-CONTRACT-01 immutable DTO constraints | `rejectsInvalidAssetRequestsAndPublicValueObjects` |
| SRV-ASSET-UI-01 real module pages and registration | `rendersAssetPagesAndRegistersThroughTheActualServiceRoute` |
| SRV-WARRANTY-01 inclusive expiry and start | `treatsCoverageStartAndExpiryAsInclusive` |
| SRV-WARRANTY-02 exclusions and ownership | `excludedIssueRemainsChargeableDuringActiveWarrantyDates`, `rejectsDifferentEntityCustomerSkuOrSerial`, `rejectsInvalidAssetTermsAndTicketIdentity` |
| SRV-SLA-01 business hours/holiday/zone arithmetic | `excludesClosedHoursWeekendsAndConfiguredHolidays`, `resolvesBusinessWindowsInTheCalendarZoneAcrossDaylightSavingChange`, `returnsZeroBusinessTimeOutsideTheWorkingCalendar` |
| SRV-SLA-02 exact target boundary and validation | `targetBoundaryIsMetAndOneSecondAfterIsBreached`, `rejectsReversedIntervalsInvalidPoliciesAndInvalidCalendars` |

## Blocked integrations

Service-ticket lifecycle/history, technician dispatch and skills, SLA monitoring on persisted tickets, parts reservation/consumption rollback, repair/return outcomes and estimates remain unimplemented. Parts effects require an accepted cross-module transaction boundary; billing remains a Finance/Workflow responsibility. The module declares dependencies on existing public APIs but remains unregistered in the root reactor/canonical application, so the module-owned routes are not yet exposed by the integrated application.