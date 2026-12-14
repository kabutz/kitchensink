<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# QA Design Observations

Instructor-facing, AI-generated observations maintained by Junie Lite. These
are maintainability notes, not behavioral defects or implementation requests.
No design patterns or refactorings are prescribed.

### DO-0001: Broad workflow responsibilities in database services

- Relevant classes: `JdbcPlatformService`, `JdbcAccountingService`, `JdbcPricingService`, `JdbcCatalogService`, `JdbcInventoryService`, `JdbcCrmService`, `JdbcCrmWorkflowService`, `JdbcProcurementService`, `JdbcQuotationService`, `JdbcSalesService`, and `JdbcFulfillmentService`.
- Observed responsibilities include persona/entity/settings/audit management and jobs; journal posting/reversal and financial reports; pricing configuration and quote simulation; product/unit/catalog publication and CSV import; inventory receipts, issues, reservations, transfers, returns and counts; CRM account hierarchy/merge plus lead, opportunity, activity and campaign workflows; supplier, requisition, sourcing, purchase-order, receipt and return workflows; quote revision, price/credit approvals, acceptance snapshots and conversion eligibility; order pricing, reservations, fulfillment, return authorization and billing allocation; and fulfillment pick waves, shipment issue, parcel allocation, rates, tracking, delivery exceptions and return inspection.
- These sizable service classes coordinate multiple business workflows with persistence, validation and transaction boundaries. Following or changing one workflow can require navigating shared service code used by other workflows, making behavior review and isolated change impact harder.
- This is an instructor-facing observation only; the straightforward baseline implementation is not being changed.

### DO-0002: Multi-purpose packaged distribution test

- Relevant class: `DistributionIT`.
- The 2,451-line test class has 12 test methods, launches the named-module application, drives many unrelated workflows over HTTP, validates restart persistence and contains custom cross-module JaCoCo analysis and thresholds.
- Test failures and coverage-gate changes therefore span process lifecycle, request setup, business scenarios and measurement logic in one file, which can make failures harder to localize and maintenance changes harder to isolate.
- This is an instructor-facing observation only; the test structure is not being changed in this QA pass.