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
| Operations | Inventory | `/inventory` | Inventory |
| Operations | Procurement | `/procurement` | Procurement |
| Finance | General Ledger | `/accounting` | Accounting |
| Finance | Financial Statements | `/accounting/reports` | Accounting |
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

Global search, tasks, workflow approvals, online storefront, fulfillment,
accounts receivable/payable, treasury, manufacturing, service, projects,
workforce, assets, subscriptions, risk and reporting dashboards do not yet have
the required route or reporting contract; no dead navigation links are shown.
The component gallery is an explicitly educational route at `/ui-gallery`.

The `ui` Spring profile is intended for the parallel UI worktree: it listens on
HTTP port 8081 and uses `./data/kitchensink-ui`, separate from the default
application database.
