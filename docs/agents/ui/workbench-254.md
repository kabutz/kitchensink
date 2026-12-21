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

## Initial HTTP-only checkpoint (historical)

This section records the earlier checkpoint only; the follow-up browser audit
below supersedes its partial status.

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

**Historical status: partial; superseded by the completed browser audit below.**
No Maven tests were run in that initial checkpoint. The HTTP smoke check was not
a substitute for the requested four-width visual and keyboard audit.

## Follow-up browser audit (2026-12-21)

The populated audit used the packaged app from `ce089ea9169626381324bb89ec8dad0a101d6199`
(`origin/master` at the time), Java `25.0.5.1`, Spring Boot `4.2.0`, the `ui`
profile, an isolated in-memory H2 database and the `SMALL` demo fixture. Startup
completed with all 132 Flyway migrations through `v25003`. Flyway warned that
H2 `2.5.252` is newer than its latest verified `2.3.232`, and that out-of-order
migrations can be non-reproducible; the app nevertheless started successfully.
The approved remote Chromium browser was driven with Playwright Python `1.66.0`.

All four routes returned HTTP `200` at `360`, `768`, `1024` and `1440` viewport
widths. `document.documentElement.scrollWidth` was:

| Route | 360 | 768 | 1024 | 1440 | Populated result |
| --- | ---: | ---: | ---: | ---: | --- |
| `/dashboard` | 360 | 768 | 1069 | 1485 | Five KPI cards and dashboard panels rendered; page overflows by 45px at 1024 and 1440. |
| `/crm/accounts` | 360 | 768 | 1024 | 1440 | 20 rows for entity 2 at each width. |
| `/catalog` | 360 | 768 | 1024 | 1440 | 20 rows for entity 2 at each width. |
| `/inventory` | 360 | 768 | 1024 | 1440 | 20 rows for entity 2 at each width. |

The dashboard KPI headings present were `Open Orders`, `Service Tickets`,
`Inventory Value`, `Aging Receivables` and `Risk Alerts`. `Purchase Pipeline`
was not a KPI card; the `Not yet reported` text read
`Revenue YTD, Purchase Pipeline`. The 45px wide-viewport overflow is visible in
the chart panels, including the `Inventory by category` graphic and
`Receivables aging` content.

### Keyboard, no-JavaScript and workbench checks

- At 360 and 768, Tab reached the skip link and then `Toggle navigation`;
  Enter and Space opened the sidebar, Escape closed it, `aria-expanded`
  followed the settled state, and focus returned to the toggle after close.
- At 1024 and 1440, the toggle was the 12th Tab stop after the primary
  navigation. Enter and Space changed the expanded/collapsed state and kept
  `aria-expanded` synchronized.
- With JavaScript disabled at 360, `/dashboard` returned `200` but the toggle
  reported `aria-expanded="true"` while the sidebar remained at `left=-300`;
  clicking the toggle did not change either value. The CRM, Catalog and
  Inventory GET filters still returned `200` and retained
  `text=retain-254` in their inputs.
- Entity isolation was checked across entities 1–4: entity 1 had no CRM,
  Catalog or Inventory rows; entities 2–4 returned 20 rows on each page with
  entity-specific results. Admin and Viewer both read entity 2 successfully;
  no permission-denial notice was triggered for those permitted reads.
- The Catalog table itself is keyboard-scrollable at 360: it has
  `tabindex="0"` and `aria-label="Scrollable table"`, and ArrowRight moved
  `scrollLeft` from 0 to 32. The CRM table's 360px scroll wrapper is 309px wide
  with 576px of content, has no tab stop, and its table has neither a caption
  nor an accessible name. The Inventory table has a caption, but its wrapper
  is not keyboard-focusable (333px wide with 851px of content at 360).
- Inventory rendered 20 reorder-threshold controls. Two serial rows for the
  same SKU/bin generated duplicate `id="reorder31"` values; the first input
  acquired two `Set threshold` labels and the second had no associated label.
  The source is `erp-inventory/src/main/resources/META-INF/kitchensink/templates/inventory/index.html`
  lines 58–60.
- This was a read-only audit: no POST forms were submitted, so retry, rollback
  and durable persistence behavior were not exercised. The in-memory fixture
  was discarded when the app stopped. No Maven tests or application code
  changes were part of this continuation.

### Findings and ownership handoff

- Dashboard overflow belongs to the UI issue scope and is recorded here for
  follow-up.
- The CRM table's missing accessible name and keyboard-focusable scroll region
  are in Core-owned `erp-crm` templates. The duplicate Inventory threshold
  identifiers/labeling and non-focusable scroll wrapper are in Logistics-owned
  `erp-inventory` templates. No matching active Core or Logistics issue was
  available, so these findings are routed to Planning/owners rather than fixed
  in this UI issue.
- The no-JavaScript sidebar toggle finding belongs to the shared shell tracked
  separately by #251; no shell changes were made here.

### Current-run screenshots

All screenshots below were captured from `ce089ea9169626381324bb89ec8dad0a101d6199`
and contain no credentials or person-level CRM records. The CRM screenshot is
filtered to one organization (`text=DEMO-SUP-8`).

- Dashboard: [360px](../../screenshots/ui-workbench-254-ce089ea-dashboard-360.png),
  [1440px](../../screenshots/ui-workbench-254-ce089ea-dashboard-1440.png),
  [360px, JavaScript disabled](../../screenshots/ui-workbench-254-ce089ea-dashboard-nojs-360.png)
- CRM accounts: [360px, one organization](../../screenshots/ui-workbench-254-ce089ea-crm-360.png)
- Catalog: [360px](../../screenshots/ui-workbench-254-ce089ea-catalog-360.png)
- Inventory: [360px](../../screenshots/ui-workbench-254-ce089ea-inventory-360.png)