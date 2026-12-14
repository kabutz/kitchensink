<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# UI navigation and routes

AI-generated educational example. Not production software.

The shared platform sidebar lists implemented entry routes only. Feature
controllers continue to enforce authorization; a hidden navigation link is not
an access-control mechanism.

| Navigation group | Label | Route | Owner |
| --- | --- | --- | --- |
| Overview | Executive Dashboard | `/dashboard` | App orchestration + Platform context |
| Customers & Sales | CRM | `/crm/accounts` | CRM |
| Customers & Sales | Catalog | `/catalog` | Catalog |
| Customers & Sales | Pricing | `/pricing` | Pricing |
| Customers & Sales | Quotations | `/quotations` | Quotations |
| Customers & Sales | Sales Orders | `/sales` | Sales |
| Customers & Sales | Online Store | `/storefront` | Storefront |
| Customers & Sales | Subscriptions | `/subscriptions` | Subscriptions |
| Operations | Inventory | `/inventory` | Inventory |
| Operations | Procurement | `/procurement` | Procurement |
| Operations | Fulfillment | `/fulfillment` | Fulfillment |
| Finance | General Ledger | `/accounting` | Accounting |
| Finance | Financial Statements | `/accounting/reports` | Accounting |
| Finance | Accounts Receivable | `/receivables` | Receivables |
| Finance | Accounts Payable | `/payables` | Payables |
| Finance | Treasury | `/treasury` | Treasury |
| Finance | Fixed Assets | `/assets` | Assets |
| People & Projects | Workforce | `/workforce` | Workforce |
| People & Projects | Projects | `/projects` | Projects |
| Management | Risk | `/risk` | Risk |
| Administration | Platform Workspace | `/` | App + Platform |
| Administration | Legal Entities | `/entities/search` | App + Platform |
| Administration | Personas | `/personas/search` | App + Platform |
| Administration | Audit History | `/audit` | App + Platform |
| Administration | Attachments | `/attachments` | App + Platform |
| Administration | About | `/about` | App |

The entity and persona controls reuse the existing POST routes and registered
session context. Notifications link to `/notifications` and display the unread
count from the selected persona/entity inbox. Help links to `/about`.

Standalone module pages share a compact platform header linking to the
implemented `/dashboard`, `/` and `/about` routes. Their page-specific
navigation remains owned by each feature module; these shared links do not
replace authorization checks or claim access to unimplemented capabilities.

The storefront, fulfillment, receivables, payables, treasury, projects,
workforce, assets, subscriptions and risk entries now point to implemented
module routes. The dashboard links to the storefront but does not embed product
or sales figures without an approved reporting contract. Manufacturing, quality,
service, workflow tasks and a consolidated reporting dashboard remain
unavailable; no dead navigation links are shown. The component gallery is an
explicitly educational route at `/ui-gallery`.

The `ui` Spring profile is intended for the parallel UI worktree: it listens on
HTTP port 8081 and uses `./data/kitchensink-ui`, separate from the default
application database.
