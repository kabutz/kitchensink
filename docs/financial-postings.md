<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Financial postings

AI-generated educational example. Not production software.

Accounting and tax effects are not inferred from inventory movements.
`erp-inventory` maintains physical quantities, FIFO cost layers and valuation,
but does not post receipt accrual, COGS, tax or other ledger entries. The
required integration contract and mandatory numerical reference case are in
`specs/00-architecture.md`; cross-module source effects remain deferred to
Workflow prompt 23.

Platform exposes `PlatformService.requireOpenFiscalPeriodForPosting`, an
administrator-only guard that must run inside the same transaction as the
posting effects. It locks the matching inclusive period until commit or
rollback and rejects missing or closed periods. Future accounting and
workflow orchestration must integrate the guard rather than rely on the
informational date lookup. `JdbcAccountingService.postDraft` invokes this
guard in its posting transaction. Future cross-module Workflow operations must
preserve that same transaction boundary; the current statement does not imply
that all stock and financial effects are already orchestrated together.

Inventory receipt, issue, transfer, count, adjustment and return transactions
are local physical-stock events only. The inventory dashboard displays
non-posting valuation from remaining FIFO-layer quantities and values. Any
future posting must coordinate inventory and Accounting inside one local
transaction, invoke the fiscal-period guard, and avoid duplicate journal
effects on retries.

Procurement purchase orders, acknowledgments, landed-cost estimates, receipts
and vendor returns are purchasing records only. A receipt retry is idempotent
within Procurement but does not create an Inventory movement or an Accounting
journal; a vendor return likewise does not reverse stock or post a credit.
Workflow prompt 23 must coordinate receipt stock, accrual, invoice/payment and
return reversals in one local transaction using stable source keys before any
of those effects are enabled.

Quotations snapshots Pricing amounts and customer-credit state for review.
Accepted quotes and their conversion-eligibility previews are not Sales orders:
they do not reserve Inventory, create receivables or post Accounting entries.
The eventual Sales/Workflow integration must preserve the accepted snapshot,
use stable source references, and coordinate stock and financial effects in
the owning modules.

Sales snapshots quote/Pricing amounts and customer-credit state, records
estimated representative commissions, and allocates already-shipped quantity
to a future billing source. None of these operations creates an invoice,
receivable, commission payable, tax journal or other Accounting entry. Sales
reservation and fulfillment call Inventory, the sole owner of physical stock
and issue movements. Return authorization only reserves the permitted return
quantity against shipped units; approval does not receive stock, refund cash
or post a credit. Workflow prompt 23 is the integration boundary for Sales
returns, Receivables invoicing and coordinated financial/stock effects.
