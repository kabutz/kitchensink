<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# UI workbench audit — issue #254

AI-generated educational example. Not production software.

## Scope and revision

This checkpoint covers `/dashboard`, `/crm/accounts`, `/catalog` and `/inventory`.
The audited source revision was `ed47e4991010d52e21ec0405a837dcb84ca5d187`
(`origin/master` at the time of the check). No application templates, shared
shell resources or domain behavior were changed; shell work tracked by #251
remains separate.

## HTTP and server-rendered checks

The packaged Java 25.0.5.1 / Spring Boot 4.2.0 UI-profile application was
started on `127.0.0.1:8081` with a fresh, isolated H2 database at
`data/ui-workbench-254`. All 67 migrations validated and the four page requests
returned HTTP 200. The database and application process were removed/stopped
after the checks; the pre-existing `data/kitchensink-ui` database was not used.

| Route | Rendered state | HTTP-only checks |
| --- | --- | --- |
| `/dashboard` | One page heading; dashboard metrics and panels rendered with unavailable/empty states | HTTP 200; two forms; no table |
| `/crm/accounts` | No matching accounts; results table omitted | HTTP 200; direct GET retained `text=retain-254` |
| `/catalog` | No products match; SKU table omitted | HTTP 200; direct GET retained `text=retain-254` |
| `/inventory` | No matching stock; empty stock table includes caption and column headings | HTTP 200; direct GET retained `text=retain-254` |

The rendered CRM, Catalog and Inventory pages had no ID-bearing non-hidden form
control without a matching `label for`. Direct HTTP requests do not execute
JavaScript, so the retained GET values confirm server-rendered filtering for
those requests only; they do not establish that the complete pages or dashboard
navigation work without JavaScript.

## Existing screenshot artifacts

The following issue-named PNGs were already untracked in the worktree before
this session. Their image dimensions match the 360px and 1440px names, but they
were not captured by this run and do not embed the browser, device scale factor
or tested source SHA. Treat them as supplementary visuals, not as evidence for
keyboard interaction or measured overflow:

- Dashboard: [360px](../../screenshots/ui-workbench-254-dashboard-360.png), [1440px](../../screenshots/ui-workbench-254-dashboard-1440.png)
- CRM accounts: [360px](../../screenshots/ui-workbench-254-crm-accounts-360.png), [1440px](../../screenshots/ui-workbench-254-crm-accounts-1440.png)
- Catalog: [360px](../../screenshots/ui-workbench-254-catalog-360.png), [1440px](../../screenshots/ui-workbench-254-catalog-1440.png)
- Inventory: [360px](../../screenshots/ui-workbench-254-inventory-360.png), [1440px](../../screenshots/ui-workbench-254-inventory-1440.png)

## Unverified acceptance criteria and findings

This environment has no Chrome/Chromium/Firefox, Node/npm, Playwright or
Selenium executable/package; the local DevTools endpoint `127.0.0.1:9222` is
also unavailable. Consequently, this run could not measure rendered overflow or
perform browser keyboard/focus checks. The existing images cover only the
360px and 1440px names; the required 768px and 1024px viewports remain
unverified.

The isolated database contained no CRM accounts or Catalog SKUs, so those
result tables were not rendered. Inventory rendered an empty table with no
stock rows. Populated-table scrolling, focusability and accessible naming
therefore remain unverified. No domain-template defect was confirmed and no
owner handoff was made from this incomplete audit.

**Status: partial; blocked on browser verification and representative data.**
No Maven tests were run. The HTTP smoke check is not a substitute for the
requested four-width visual and keyboard audit; do not mark #254 `status:review`
until those checks are completed and actual results are recorded.