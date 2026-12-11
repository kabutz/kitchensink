# QA Design Observations

Instructor-facing, AI-generated observations maintained by Junie Lite. These
are maintainability notes, not behavioral defects or implementation requests.
No design patterns or refactorings are prescribed.

### DO-0001: Broad workflow responsibilities in database services

- Relevant classes: `JdbcPlatformService`, `JdbcAccountingService`, `JdbcPricingService`, `JdbcCatalogService`, `JdbcInventoryService`, `JdbcCrmService`, `JdbcCrmWorkflowService`, `JdbcProcurementService`, and `JdbcQuotationService`.
- Observed responsibilities include persona/entity/settings/audit management and jobs; journal posting/reversal and financial reports; pricing configuration and quote simulation; product/unit/catalog publication and CSV import; inventory receipts, issues, reservations, transfers, returns and counts; CRM account hierarchy/merge plus lead, opportunity, activity and campaign workflows; supplier, requisition, sourcing, purchase-order, receipt and return workflows; and quote revision, price/credit approvals, acceptance snapshots and conversion eligibility.
- These sizable service classes coordinate multiple business workflows with persistence, validation and transaction boundaries. Following or changing one workflow can require navigating shared service code used by other workflows, making behavior review and isolated change impact harder.
- This is an instructor-facing observation only; the straightforward baseline implementation is not being changed.