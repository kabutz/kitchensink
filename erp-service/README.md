# Service

AI-generated educational example. Not production software.

This module currently contains pure warranty-eligibility and business-time SLA calculations. It does not persist service assets/tickets, select an actual shipment or customer, schedule technicians, reserve/consume parts, process returns, create estimates or bill. Its snapshot references are opaque; later adapters must resolve the actual CRM, Catalog, Sales, Inventory and Fulfillment records through their public APIs.

## Warranty coverage (`SRV-WARRANTY-01`–`SRV-WARRANTY-02`)

- The installed asset snapshot carries entity, CRM customer, Catalog SKU, serial, source Sales order and source Fulfillment shipment identifiers plus inclusive start/end dates and normalized excluded issue codes.
- Ticket entity, customer, SKU and serial must all match the asset snapshot or evaluation fails with `IllegalArgumentException`.
- Coverage precedence is `NOT_YET_ACTIVE` before the start, `EXPIRED` after the inclusive end, `EXCLUDED` for an active-date issue code exclusion, and `COVERED` otherwise. This is eligibility only, not a guarantee of warranty payment or a billing decision.

## Business-time SLA (`SRV-SLA-01`–`SRV-SLA-02`)

`ServiceSlaCalculator` intersects the ticket interval with a local daily open/close window for configured weekdays, excluding holidays, and resolves dates in the configured `ZoneId`. Overnight shifts and breaks are not modeled. It preserves exact `Duration`; elapsed time equal to the SLA target is not breached, and breach begins strictly after that boundary.

Example: with Europe/Berlin hours 09:00–17:00 Monday–Friday, a ticket opened at 09:00 local and measured at 11:00 local has exactly two business hours elapsed. A two-hour target is still met at 11:00 and is breached one second later.

| Rule | Test evidence |
| --- | --- |
| SRV-WARRANTY-01 inclusive expiry and start | `treatsCoverageStartAndExpiryAsInclusive` |
| SRV-WARRANTY-02 exclusions and ownership | `excludedIssueRemainsChargeableDuringActiveWarrantyDates`, `rejectsDifferentEntityCustomerSkuOrSerial`, `rejectsInvalidAssetTermsAndTicketIdentity` |
| SRV-SLA-01 business hours/holiday/zone arithmetic | `excludesClosedHoursWeekendsAndConfiguredHolidays`, `resolvesBusinessWindowsInTheCalendarZoneAcrossDaylightSavingChange`, `returnsZeroBusinessTimeOutsideTheWorkingCalendar` |
| SRV-SLA-02 exact target boundary and validation | `targetBoundaryIsMetAndOneSecondAfterIsBreached`, `rejectsReversedIntervalsInvalidPoliciesAndInvalidCalendars` |

## Blocked integrations

No installed-asset or service-ticket database, page, lifecycle history or ownership adapter exists. A future adapter must resolve the CRM account and Sales order, confirm the Fulfillment shipment/serial lineage, and enforce entity scope before calling these calculations. Parts reservation/consumption rollback and duplicate work-order completion require an accepted cross-module transaction boundary; hand billing remains a Finance/Workflow responsibility. This module currently has no production business-module dependency edges and is not registered in the root reactor/application.