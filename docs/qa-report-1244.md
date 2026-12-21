<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# QA report — issue #1244

AI-generated educational QA record. Not production software.

## Scope and baseline

This report covers REQ-0001 step 7, acceptance criteria 1 and 7: 1440px
reference comparisons, responsive widths, keyboard navigation and 200% zoom.
The named-module UI distribution was rebuilt and tested on source SHA
`8bb357bc1d4f1965d183686ada1d84694d197980`, which was `origin/master` when
the browser run began. `origin/master` has since advanced to
`310930918f153c45cf3772c663f4754e3d9d827e` in seven commits affecting business
services, contracts, documentation and tests. This report is pinned to the
tested SHA; the later integrated changes were not re-tested.

The runtime used Java `25.0.5.1`, remote Chromium `160.0.8195.19`, and an
isolated file-based H2 database seeded with the `SMALL` fictional demo profile.
No application source was changed.

## Verification results

- **Responsive widths:** 28 published routes and 13 linked record pages were
  checked at 360, 768, 1024, 1440 and 1920 CSS pixels. All passed except
  `/fulfillment` at 768px: document and body width were 782px against a 768px
  viewport (14px overflow). Layout diagnostics show the primary button ending
  at x=782px and table content extending to x=986px. This reproduces the
  already tracked defect [#1257](https://github.com/kabutz/kitchensink/issues/1257)
  on the tested SHA; see the [768px capture](screenshots/req0001-65-fulfillment-overflow-768-8bb357b.png).
  The remaining four widths passed for that page.
- **Keyboard:** the harness reached every visible tab stop on all 41 tested
  routes. At 360px, Tab first focuses the skip link, then the navigation
  toggle; Enter opens the sidebar, and Escape closes it and restores toggle
  focus.
- **200% zoom:** all 41 routes passed with a 720 CSS-pixel viewport at device
  scale factor 2, the remote-browser equivalent of 200% zoom at 1440px. This
  checks the reflowed CSS viewport; browser chrome zoom controls are not
  exposed by the remote Playwright endpoint.
- **Authorization:** `/audit` and `/personas/search` returned the expected
  Viewer `403` responses. All other published routes and captured record pages
  returned `200`.
- **Reference comparison:** the current dashboard retains the reference's
  dark shell, kitchen banner, tinted KPI cards, iconography and chart panels;
  its unavailable Revenue YTD is explicitly labeled “Not yet reported” rather
  than fabricated. The Sales list matches the workbench's dense table, filters,
  status badges and pagination, but does not have the reference's four-card
  summary row; summary cards are optional under section 8 of the UI spec. The
  Sales order detail follows the reference's workflow, lines, summary and
  action hierarchy. These are structural comparisons, not
  pixel-perfect/data-fixture comparisons, as specified by
  [`specs/30-ui-design.md`](../specs/30-ui-design.md#11-visual-references).
- **Record-route coverage:** 13 modules exposed a linked record in the seeded
  `DEMO-MFG` entity. No record link was available for Inventory, Procurement
  or Subscriptions in this fixture; Assets and Workforce have no linked record
  route from their current landing pages. Their published landing pages were
  still included in the responsive and keyboard checks.

### Reference comparisons at 1440px

| Approved reference | Current application page | Captured result |
| --- | --- | --- |
| [Dashboard mockup](../specs/ui-reference/dashboard.png) | `/dashboard` | [1440px screenshot](screenshots/req0001-65-dashboard-1440-8bb357b.png) |
| [List workbench](../specs/ui-reference/workbench.png) | `/sales` | [1440px screenshot](screenshots/req0001-65-sales-1440-8bb357b.png) |
| [Record detail](../specs/ui-reference/record-detail.png) | `/sales/orders/1501` | [1440px screenshot](screenshots/req0001-65-sales-record-sales-orders-1501-1440-8bb357b.png) |

### Published-route screenshots

Every listed route was captured at a 1440 × 900 viewport. The access-denied
screenshots are expected for the Viewer persona.

| Route | Result | Screenshot |
| --- | ---: | --- |
| `/` | 200 | [Platform workspace](screenshots/req0001-65-platform-home-1440-8bb357b.png) |
| `/about` | 200 | [About](screenshots/req0001-65-about-1440-8bb357b.png) |
| `/accounting` | 200 | [General ledger](screenshots/req0001-65-accounting-1440-8bb357b.png) |
| `/accounting/reports` | 200 | [Financial statements](screenshots/req0001-65-accounting-reports-1440-8bb357b.png) |
| `/assets` | 200 | [Asset register](screenshots/req0001-65-assets-1440-8bb357b.png) |
| `/attachments` | 200 | [Attachments](screenshots/req0001-65-attachments-1440-8bb357b.png) |
| `/audit` | 403 | [Access denied](screenshots/req0001-65-audit-1440-8bb357b.png) |
| `/catalog` | 200 | [Catalog](screenshots/req0001-65-catalog-1440-8bb357b.png) |
| `/crm/accounts` | 200 | [CRM accounts](screenshots/req0001-65-crm-accounts-1440-8bb357b.png) |
| `/dashboard` | 200 | [Dashboard](screenshots/req0001-65-dashboard-1440-8bb357b.png) |
| `/entities/search` | 200 | [Entity search](screenshots/req0001-65-entities-search-1440-8bb357b.png) |
| `/fulfillment` | 200 | [Fulfillment](screenshots/req0001-65-fulfillment-1440-8bb357b.png) |
| `/inventory` | 200 | [Inventory](screenshots/req0001-65-inventory-1440-8bb357b.png) |
| `/notifications` | 200 | [Notifications](screenshots/req0001-65-notifications-1440-8bb357b.png) |
| `/payables` | 200 | [Payables](screenshots/req0001-65-payables-1440-8bb357b.png) |
| `/personas/search` | 403 | [Access denied](screenshots/req0001-65-personas-search-1440-8bb357b.png) |
| `/pricing` | 200 | [Pricing](screenshots/req0001-65-pricing-1440-8bb357b.png) |
| `/procurement` | 200 | [Procurement](screenshots/req0001-65-procurement-1440-8bb357b.png) |
| `/projects` | 200 | [Projects](screenshots/req0001-65-projects-1440-8bb357b.png) |
| `/quotations` | 200 | [Quotations](screenshots/req0001-65-quotations-1440-8bb357b.png) |
| `/receivables` | 200 | [Receivables](screenshots/req0001-65-receivables-1440-8bb357b.png) |
| `/risk` | 200 | [Risk](screenshots/req0001-65-risk-1440-8bb357b.png) |
| `/sales` | 200 | [Sales orders](screenshots/req0001-65-sales-1440-8bb357b.png) |
| `/storefront` | 200 | [Storefront](screenshots/req0001-65-storefront-1440-8bb357b.png) |
| `/subscriptions` | 200 | [Subscriptions](screenshots/req0001-65-subscriptions-1440-8bb357b.png) |
| `/treasury` | 200 | [Treasury](screenshots/req0001-65-treasury-1440-8bb357b.png) |
| `/ui-gallery` | 200 | [UI gallery](screenshots/req0001-65-ui-gallery-1440-8bb357b.png) |
| `/workforce` | 200 | [Workforce](screenshots/req0001-65-workforce-1440-8bb357b.png) |

### Linked record screenshots

| Module | Record route | Screenshot |
| --- | --- | --- |
| CRM | `/crm/accounts/270` | [Account](screenshots/req0001-65-crm-record-crm-accounts-270-1440-8bb357b.png) |
| Catalog | `/catalog/sku/1` | [Product](screenshots/req0001-65-catalog-record-catalog-sku-1-1440-8bb357b.png) |
| Pricing | `/pricing/book?id=2` | [Price book](screenshots/req0001-65-pricing-record-pricing-book-1440-8bb357b.png) |
| Quotations | `/quotations/2` | [Quotation](screenshots/req0001-65-quotations-record-quotations-2-1440-8bb357b.png) |
| Sales | `/sales/orders/1501` | [Sales order](screenshots/req0001-65-sales-record-sales-orders-1501-1440-8bb357b.png) |
| Storefront | `/storefront/products/1` | [Storefront product](screenshots/req0001-65-storefront-record-storefront-products-1-1440-8bb357b.png) |
| Fulfillment | `/fulfillment/waves/218` | [Pick wave](screenshots/req0001-65-fulfillment-record-fulfillment-waves-218-1440-8bb357b.png) |
| Accounting | `/accounting/journal/2628` | [Journal](screenshots/req0001-65-accounting-record-accounting-journal-2628-1440-8bb357b.png) |
| Receivables | `/receivables/invoices/217` | [Invoice](screenshots/req0001-65-receivables-record-receivables-invoices-217-1440-8bb357b.png) |
| Payables | `/payables/invoices/62` | [Invoice](screenshots/req0001-65-payables-record-payables-invoices-62-1440-8bb357b.png) |
| Treasury | `/treasury/accounts/1` | [Bank account](screenshots/req0001-65-treasury-record-treasury-accounts-1-1440-8bb357b.png) |
| Projects | `/projects/1` | [Project](screenshots/req0001-65-projects-record-projects-1-1440-8bb357b.png) |
| Risk | `/risk/items/2` | [Risk item](screenshots/req0001-65-risk-record-risk-items-2-1440-8bb357b.png) |

## Commands and outcomes

- `./mvnw -B -pl erp-app -am -Dtest=UiWebTest -Dsurefire.failIfNoSpecifiedTests=false verify`
  — passed; 14 `UiWebTest` tests and the packaged `ModuleResourceCollisionIT`
  passed with zero failures, errors or skips.
- `PYTHONDONTWRITEBYTECODE=1 /usr/local/bin/playwright-python erp-app/src/test/scripts/dashboard_responsive_browser_test.py`
  — 3 existing dashboard browser checks passed.
- `PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s erp-app/src/test/scripts -v`
  — 12 Python checks passed.
- `PYTHONDONTWRITEBYTECODE=1 KITCHENSINK_TESTED_SHA=8bb357b /usr/local/bin/playwright-python erp-app/src/test/scripts/req0001_browser_acceptance_test.py`
  — 2 tests ran; keyboard/navigation checks passed, while the responsive test
  failed only on the already filed `/fulfillment` overflow described above.
- `./scripts/check-licenses.sh` — passed; 2,142 files inspected, 0 errors.

## Change counts

- Production code: 0 lines added or deleted.
- Test code: 343 lines added in `req0001_browser_acceptance_test.py`.
- Documentation: 143 lines added in this report.
- Screenshots: 42 PNGs (41 route captures plus the 768px overflow capture).

No application fix is included: the overflow is tracked separately as issue
[#1257](https://github.com/kabutz/kitchensink/issues/1257). The report and
known-failing reproduction remain isolated on this issue branch for review.