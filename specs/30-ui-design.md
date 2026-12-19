<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP — UI implementation specification

## 1. Assignment and precedence

Implement the approved KitchenSink ERP visual design throughout the existing Java 25, Spring Boot, Maven/JPMS, Thymeleaf and Bootstrap 5 application. This is an executable implementation brief for Copilot Agent, not a request for another design proposal. Read `00-architecture.md`, the existing module specifications and `docs/implementation-status.md` before editing. Inspect the repository; reuse existing routes, services, public contracts, session context, tests and dependency versions. The existing specifications govern domain behavior, authorization, transactions and accounting; this document governs presentation. Do not change business behavior just to fit a mockup. If a capability is not implemented yet, document the missing dependency and implement its UI when that module is built. Never fabricate working links, data or successful actions.

### 1.1 Visual references

The look shown in these images is the required look, not loose inspiration: deep navy surfaces, tinted and softly lit cards, teal highlights, a colored icon on every module and panel, dense but calm data, and the kitchen scene in the dashboard header.

**Executive dashboard** (primary reference):

![Executive dashboard mockup](ui-reference/dashboard.png)

**List workbench** (every module list page):

![List workbench mockup](ui-reference/workbench.png)

**Record detail** (every document and master-data page):

![Record detail mockup](ui-reference/record-detail.png)

**Foundations and components:** [`ui-reference/design-system.png`](ui-reference/design-system.png) and [`ui-reference/components.png`](ui-reference/components.png).

The workbench and record images were rendered from the values in section 4, so they show that those values produce the intended result. The other three are illustrations.

Artwork to ship:

- `ui-assets/kitchen-banner.webp`: kitchen scene with duck, tap, mug and sticky note, for the dashboard header. Decorative.
- `ui-assets/kitchensink-logo.webp`: smiling sink with business motifs, transparent, for the expanded sidebar and About. Replaces `kitchensink-mark.svg`.
- `ui-assets/kitchensink-icon.svg`: compact mark and favicon.
- `ui-assets/kitchensink-monochrome.svg`: single-color mark, including print use.
- `ui-assets/kitchensink-duck.webp`: rubber duck with sunglasses, transparent, for benign empty states and About. Replaces `kitchensink-duck.svg`.

The images are not data fixtures or pixel-perfect acceptance criteria. Match their hierarchy, color, depth, density and iconography; where a dimension or color differs, this text takes precedence. Known differences: the top bar is 64px and the sidebar 248px; avatars show initials, not photographs; there are no product ratings; revenue and order counts do not share one axis. Use Everything But the Kitchen Sink Ltd. as the default fictional company, not the incidental company names in the images. Show data from the actual application.

## 2. Brand and tone

Product name: KitchenSink ERP. Render KitchenSink in off-white and ERP in turquoise. Tagline: THE ALL-IN-ONE BUSINESS SUITE. The sticky note “One ERP to rule them all!” is part of the dashboard banner artwork. Optional empty-state line: “Nothing down the drain yet.” Humor belongs in branding, harmless empty states and the About page, never in serious accounting failures, validation messages, risk alerts or destructive confirmations. Use the supplied artwork; do not hotlink it, rasterize the SVGs or redraw them on each screen. Use HTML text for the wordmark rather than baking text into the artwork. Expanded sidebar logo 168 × 99 CSS pixels; duck 96px wide in empty states, up to 240px on About; compact icon 36 × 36; favicon SVG. Add suitable alt text for standalone marks and empty alt when adjacent text already identifies the product. The footer and About page must state “AI-generated educational example for design patterns exercises. Not production software.” Retain the application's existing provenance notices. No representation of endorsement by Apache OFBiz or other software vendors.

## 3. Technical constraints and asset ownership

- Use Bootstrap 5.3+ compatible with the existing pinned version, with `<html lang="en" data-bs-theme="dark">`; no frontend build chain. Keep all CSS, JS, SVG, icons and fonts local. Do not add a remote analytics service or remote font. The typeface is Inter (SIL Open Font License 1.1), served locally as variable WOFF2 files for the Latin and Latin Extended ranges, with `font-display: swap` and the system fonts as fallback. Ship its license text and add it to the third-party inventory and notices.
- Use existing Bootstrap Icons or a locally bundled, licensed outline icon set; if none exists, create a small SVG sprite with consistent 24 × 24 viewBox, 1.75–2 stroke width, round line caps. Section 4.5 says where icons are required. Decorative icons aria-hidden; label icon-only controls. Avoid emoji as navigation icons.
- Prefer Bootstrap grid, forms, utilities, dropdowns, offcanvas, collapse, modal, toast and tabs. Only add custom CSS where needed. Use vanilla JS for keyboard shortcuts, preferences, chart rendering and progressive enhancements. No client-side duplicate business rules. No React, Angular, Vue, HTMX requirement, jQuery, TypeScript, npm or CDN. Use existing libraries if already approved and document any additions.
- The platform module owns the shared shell, fragments, asset serving, navigation contract and UI conventions. Each feature module owns its page templates and presentation DTOs. App/workflow own cross-module orchestration pages where existing architecture requires it. Do not introduce reverse dependencies, split packages, broad reflection opens or a separate frontend service. Preserve named JPMS launch. Follow existing resource-loading conventions and prove resources are visible from the packaged module-path distribution.
- Illustrative resource layout (adapt to existing conventions):

```
erp-platform/src/main/resources/
  templates/platform/layout.html
  templates/platform/fragments/{brand,sidebar,topbar,footer,breadcrumbs,page-header,alerts,forms,table,pagination,status,kpi,empty-state,modal,chart,workflow}.html
  static/kitchensink/css/{tokens,bootstrap-overrides,shell,components,pages,print}.css
  static/kitchensink/js/{shell,forms,charts}.js
  static/kitchensink/img/{kitchensink-icon,kitchensink-monochrome}.svg
  static/kitchensink/img/{kitchensink-logo,kitchensink-duck,kitchen-banner}.webp
  static/kitchensink/fonts/...
  static/kitchensink/icons/sprite.svg
  static/kitchensink/vendor/...
erp-<feature>/src/main/resources/templates/<feature>/...
```

Avoid duplicate generic shell templates across modules. Do not over-engineer a component framework or turn every repeated line into a Java abstraction: this is a teaching baseline. Prefer ordinary explicit Thymeleaf fragments and CSS classes. Document public fragment parameters and example usage. Use `th:text` for untrusted text, not `th:utext`; use safe URL builders and framework escaping. No inline event handlers, no secrets, no unsafe JS interpolation. Chart data may use safe framework JSON serialization or escaped data attributes; never concatenate untrusted JSON into scripts. No raw HTML from business records.

## 4. Visual system

### 4.1 Tokens

Use the following as the canonical CSS starting point; adjust only for accessibility, and record deviations. All components consume tokens, not arbitrary colors. Default dark mode only; printable documents use light backgrounds.

```css
:root, [data-bs-theme="dark"] {
  color-scheme: dark;
  --ks-bg: #0b1220;
  --ks-surface: #111827;
  --ks-surface-raised: #162235;
  --ks-surface-hover: #1d2b3d;
  --ks-border: #233047;
  --ks-border-control: #62748b;
  --ks-text: #f3f4f6;
  --ks-muted: #9ca3af;
  --ks-primary: #24e0c8;
  --ks-primary-hover: #62f0de;
  --ks-on-primary: #062923;
  --ks-blue: #3ba7ff;
  --ks-success: #22c55e;
  --ks-warning: #f59e0b;
  --ks-danger: #ef4444;
  --ks-danger-text: #ff8585;
  --ks-purple: #a855f7;
  --ks-purple-text: #d3b0ff;
  --ks-focus: #7eeaff;
  --ks-radius-sm: 8px;
  --ks-radius: 10px;
  --ks-radius-lg: 16px;
  --ks-sidebar-width: 248px;
  --ks-sidebar-collapsed: 72px;
  --ks-topbar-height: 64px;
  --ks-gutter: 16px;
  --ks-link: #6cbcff;
  --ks-caption: #c4ccd8;
  /* Tone channels, for use as rgb(var(--ks-tone-teal) / 16%) */
  --ks-tone-teal: 36 224 200;
  --ks-tone-blue: 59 167 255;
  --ks-tone-green: 34 197 94;
  --ks-tone-amber: 245 158 11;
  --ks-tone-red: 239 68 68;
  --ks-tone-purple: 168 85 247;
  --ks-tone-neutral: 148 163 184;
  /* Readable text in each tone, on tinted or dark surfaces */
  --ks-teal-text: #5ff0dd;
  --ks-blue-text: #8accff;
  --ks-green-text: #6ee79a;
  --ks-amber-text: #fbc25c;
  --ks-red-text: #ff9d9d;
  --ks-neutral-text: #cbd5e1;
  /* Depth */
  --ks-edge-light: inset 0 1px 0 rgb(255 255 255 / 5%);
  --ks-shadow: 0 8px 24px rgb(0 0 0 / 22%);
  --ks-font: "Inter", system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;
  --bs-body-bg: var(--ks-bg);
  --bs-body-color: var(--ks-text);
  --bs-body-font-family: var(--ks-font);
  --bs-secondary-color: var(--ks-muted);
  --bs-tertiary-bg: var(--ks-surface-raised);
  --bs-border-color: var(--ks-border);
  --bs-primary: #24e0c8;
  --bs-primary-rgb: 36, 224, 200;
  --bs-link-color: #6cbcff;
  --bs-link-hover-color: #7eeaff;
}
```

Bootstrap component-specific variables (e.g. `.btn-primary` --bs-btn-* and `.table` --bs-table-*) must also be overridden explicitly; setting root --bs-primary alone does not theme compiled Bootstrap rules. Primary buttons dark text on teal, secondary buttons neutral, destructive actions red with tested contrast. Use light red text on dark for error text. Focus outline 2px solid focus token with 2px offset; never suppress without equivalent. Test contrast at final composited colors; aim WCAG 2.2 AA, 4.5:1 normal text, 3:1 large text and essential control boundaries. Don't use subtle panel borders as the only indication of interactive controls. Outside the recipes below, use flat token colors. No glassmorphism, no glow except where a recipe gives one, no distracting motion.

### 4.2 Typography

Page title 28/36 px (36/44 dashboard), section heading 20/28, card heading 16/22, body 14/21, form labels 14/20, table 13–14/20, helper text 12/18, KPI value 24–32/36. Titles and KPI values use a letter spacing of −0.02em. Use rem units for text and allow zoom. Weight 400 body, 500 labels, 600 titles, 700 KPI. Use `font-variant-numeric: tabular-nums` for money, stock, dates and identifiers where useful. Right-align numerical table columns. Use 4, 8, 12, 16, 24, 32, 48px spacing scale. Cards 16px padding dense, 24px comfortable, with 12px between KPI cards and 16px between panels. Avoid all-caps except tiny brand tagline. All financial formatting uses entity currency and explicit locale; do not assume dollars. No rounding of values in editable inputs beyond domain precision.

### 4.3 Surfaces and depth

Depth comes from layered navy surfaces, a hairline of light on the top edge and one soft shadow. Implement these recipes once, in the shared stylesheets. `<tone>` is one of the seven tone channels.

| Surface | Recipe |
|---|---|
| Page background | `--ks-bg` with two faint fixed glows: teal at 7% from the top right, blue at 5% from the bottom left, each fading to transparent by 60% |
| Sidebar | Vertical gradient `#131d2e` to `#0d1523`, border on the right |
| Top bar | `--ks-bg` at 92%, border below |
| Panel | Gradient at 160° from `--ks-surface-raised` to `--ks-surface` at 70%; 1px `--ks-border`; `--ks-radius-lg`; `--ks-edge-light` and `--ks-shadow` |
| KPI card | `--ks-surface` under a radial gradient from the top left corner, `<tone>` at 26% falling to 7%; border `<tone>` at 38%; same radius, edge and shadow as a panel |
| Table header row | `--ks-surface-hover` at 45% |
| Table row on hover | `--ks-surface-hover`; rows separated by 1px `--ks-border`, no zebra striping |
| Status pill | Background `<tone>` at 16%, border `<tone>` at 50%, text in that tone's `-text` token, 12px semibold, 8px radius |
| Active navigation entry | Horizontal gradient, teal 42% to 16%; teal border at 50%; white text; soft teal glow `0 0 18px` at 14% |
| Primary button | Vertical gradient `#3cebd4` to `#1fcfb9` with `--ks-on-primary` text and a teal shadow `0 4px 16px` at 22% |
| Secondary button | `--ks-surface-raised`, border `--ks-border-control` |
| Destructive button | Red at 12%, border red at 65%, text `--ks-danger-text` |
| Input, select, filter | `--ks-surface`, border `--ks-border-control`, `--ks-radius`, 40px high |

Computed at the strongest point of each tint, these combinations reach at least 4.5:1 for text and 3:1 for icons and control borders. Use `--ks-caption` rather than `--ks-muted` for captions on tinted cards, and the `-text` tokens rather than the plain colors for colored text. Recheck contrast if a tint is changed.

### 4.4 Meaning of color

Teal is the brand, the primary action and the current location. Links and the current page number are blue. Green, amber and red carry the status meanings in section 7. A KPI card's tint identifies the metric and is not a status. Never convey anything by color alone.

### 4.5 Icons

- Every navigation entry has its own recognizable outline icon, at 20px. Two entries in the same group never share one.
- Every module's page header shows the module's navigation icon at 26px in a 52px rounded teal-tinted tile.
- Every dashboard panel and record panel heading has a 26px teal icon to the left of its title and description.
- KPI cards show a 22px icon in the card's tone. Workflow stages and task rows show an icon in a tinted tile.
- Icons take `currentColor` strokes with no fill, and must be visible on the dark background wherever they appear.

### 4.6 Motion

Color, border and shadow transitions of at most 150ms on interactive elements; nothing moves or scales. Remove them under `prefers-reduced-motion`.

## 5. Application shell

Every HTML page of every module appears inside this shell: the same sidebar, top bar, entity and persona controls, notifications and footer, with the current module highlighted. A page never falls back to a reduced header because its module does not supply shell information. The only exceptions are print views, and error pages raised when the shell's context cannot be established.

Desktop >=1200px: fixed-width left sidebar (248px expanded, 72px collapsed), sticky 64px top bar, main content with 16–24px gutter. Sidebar scrolls independently if necessary; no nested page-wide scroll traps. Main region min-width:0. Desktop navigation persists across pages; save only cosmetic collapsed preference in localStorage. Mobile <992px uses Bootstrap offcanvas navigation, no persistent sidebar; restore focus to opener on close. 992–1199px default compact sidebar, expandable. Top bar flex layout: menu toggle, legal entity selector, global search, help, notification bell, persona menu. On small screens collapse entity and search into reachable controls, keeping active entity visible in page context. Sticky header must not obscure focused content; use scroll padding. Footer unobtrusive.

Navigation groups and default order (map to existing real routes):

| Group | Entries |
|---|---|
| Overview | Executive Dashboard, My Tasks |
| Customers & Sales | CRM, Catalog, Pricing, Quotations, Sales Orders, Online Store, Subscriptions |
| Operations | Inventory, Procurement, Fulfillment, Manufacturing, Quality, Service |
| Finance | Invoicing/AR, Accounts Payable, General Ledger, Treasury, Fixed Assets |
| People & Projects | Workforce, Projects |
| Management | Risk, Workflow, Reports |
| Administration | Settings, Users/Personas, Legal Entities, Audit, About |

Use consistent labels in breadcrumbs, page titles and menu. Expand the active group, mark exactly one current page with aria-current=page, use aria-expanded on expandable groups, visible focus, and tooltips or labels for collapsed links. Use links for navigation, buttons for actions. Only register implemented routes visible to current persona; if module unavailable, omit or clearly mark unavailable without dead href. Never infer authorization from navigation visibility; server must enforce it. Maintain active navigation using explicit route metadata, not brittle string substring matches. Preserve current entity and persona across requests via existing server-side context. Switching entity must clear incompatible selections and revalidate record access. No open redirects.

Global search: Ctrl/Cmd+K focuses input or opens accessible search dialog; ESC closes. Server-side paginated results grouped by customer, product, order, invoice, etc.; search via authorized module APIs, not direct cross-module SQL. Support reference exact matches, case-insensitive name search, empty and no-results states. Limit results, validate input, escape output. When search functionality is not yet available use an explicitly labeled unavailable control or omit it, not fake results. Notifications show actual unread count and link to real task/alert records. Persona menu: current display name, role and initials avatar; use existing local persona switch mechanism, never imply real production authentication. Help opens local user guide/context help.

## 6. Executive dashboard

Implement dashboard using server-side presentation models with entity/date/period context. Header: greeting derived from persona (or neutral “Welcome”), page heading Executive Dashboard, subtitle “A real-time view of your business — from sales and operations to finance, service and risk.” The header is a panel 148px high with `kitchen-banner.webp` at its right edge, scaled to the panel's height, and a gradient from opaque navy at 38% of the width to transparent at 62% so that the picture dissolves into the panel. Text never overlaps the visible picture. The image is a decorative background with no alternative text, and is hidden below 992px. Display a meaningful as-of time (not a fake live indicator). Use existing clock/timezone and reporting contracts.

Seven KPIs in mockup order: Revenue YTD, Open Orders, Inventory Value, Aging Receivables, Purchase Pipeline, Service Tickets, Risk Alerts. On >=1600px seven columns if values fit; otherwise use responsive grid with four, two or one columns (minimum 160px), no horizontal clipping. Each card: icon, title, formatted value, optional change plus comparator and sparkline, link to actual filtered detail. Tones green, blue, amber, red, teal, teal, amber respectively, using the KPI card recipe; category tint is not status. Layout: icon and title on one line, value, delta, comparator, and the sparkline filled with a fading tint in the bottom right corner. Delta color reflects favorable/unfavorable business direction (more overdue receivables is bad, fewer service tickets may be good only if metric defined). When no previous comparison, show “No comparison available,” never fake zero or percentage. For a legitimate zero, show zero; unavailable distinct from zero. A metric whose source is not connected gets no card: the remaining cards reflow to fill the row, and one line of muted text below them names the metrics that are not yet reported. Use signed numbers and explicit arrow or text, not color alone.

Metric definitions must come from reporting/business contracts. Revenue YTD: posted revenue net of credits, exclusive of tax, in reporting currency and entity fiscal year; open orders: nonterminal confirmed orders; inventory value: on-hand valuation using the existing accounting policy; aging receivables: open AR at as-of date, show overdue separately; purchase pipeline: remaining committed purchase value (document exact net/gross convention); service tickets: nonterminal ticket count; risk alerts: open actionable alerts by severity. If actual domain definition differs, document it and use consistent definitions across dashboard and detail. Never sum mixed currencies without documented conversion; show separate currency totals or reporting conversion if supported. Avoid N+1 queries; aggregate server-side; dashboard GET must not mutate data. Before reporting module exists use implemented public metrics only, omit unavailable cards or show honest unavailable state.

Main dashboard rows on wide desktop:

- Row A: Sales Trend (5/12), Inventory Status (4/12), Receivables Aging (3/12). At narrower sizes stack or 6/12 + full-width as fits. Sales trend two series revenue and order count, separate labeled axes or separate aligned plots because units differ; period selector 30 days/quarter/12 months supported by data. Inventory category horizontal bars with label/value/share, top categories plus Other. Aging donut with Current, 1–30 days overdue, 31–60, 61–90, >90 days overdue (or existing documented buckets); totals reconcile, not hardcoded screenshot figures. Display amount and percentage with consistent rounding. Zero total: empty state rather than a misleading full donut.
- Row B: Recent Transactions (6/12), Workflow Tasks & Approvals (3/12), Online Store (3/12). Recent table: date, type, reference, customer/supplier, amount, status; filters All/Sales/Purchases/Payments/More; pagination and reference links. Tasks: title, reference, amount if relevant, due date/status, Review link; authorization and state checks on action. Store: 2–3 real products with local image or category placeholder, price/currency, stock availability, browse catalog link. No fake ratings or arbitrary photos; if ratings unsupported omit them.
- The ledger statements and their date range already on the dashboard stay available, in panels below Row B. The KPI strip and charts come first.
- Each panel has icon, heading, optional description, actions and meaningful loading/empty/error states. Server-rendered page should render useful values without JavaScript. No mandatory polling. If refresh exists make it explicit and avoid disrupting focus.

## 7. Reusable UI contracts

Use simple Thymeleaf fragments with explicit arguments; adapt names to project conventions. Example calls: `pageHeader(title, subtitle, breadcrumbs)`, `statusBadge(label, tone)`, `metricCard(metric)`, `pagination(page, query)`, `emptyState(title, message, actionUrl, actionLabel)`, `fieldErrors(field)`, `alerts(messages)`. Controllers provide typed immutable presentation records where appropriate, not domain internals or repositories. Validate tones against a fixed enum/allowlist before mapping to CSS. Use ordinary Bootstrap markup for custom tables and forms rather than inventing a universal metadata-driven UI engine.

| Component | Required behavior |
|---|---|
| Page header | Breadcrumb, module icon tile, title with status where relevant, subtitle, one primary action, optional secondary dropdown, entity/date context |
| Button | primary teal, secondary neutral, outline, text/link, danger; normal/hover/focus/disabled/loading; no unlabeled icon buttons |
| Card | panel recipe from 4.3, icon and heading, optional footer; avoid unnecessary nesting |
| KPI | title, icon, amount/count, trend, comparison, drill-down, unavailable state |
| Status | text + semantic color, optional icon; no clickable badge unless it actually filters or navigates |
| Toolbar | search, filters, date range, clear, result count, create/export if permitted; wraps on mobile |
| Table | caption or heading, column labels, row links, numeric alignment, hover/focus, pagination, empty/error |
| Form field | visible label, required indication, help, field-level error, retained value, accessible descriptions |
| Alert | success/info/warning/error, clear message and optional dismissal; persistent critical errors |
| Modal | focused confirmation or short edit only; Escape, focus trap, return focus, explicit cancel |
| Drawer | optional read-only preview or filter panel; full page fallback |
| Tabs | related sections, real URLs for independently loadable content, correct semantics for in-page tabs |
| Timeline | vertical line with teal markers; chronological date, actor, action, reference and notes; audit read-only |
| Workflow stepper | ordered 44px icon tiles joined by a line; completed teal, current blue, later stages neutral, blocked red; ordered stages, completed/current/pending/blocked labels, links where appropriate |
| Empty state | explain absence, suggested next action only if authorized; optional duck mascot for benign cases |
| Product card | image/placeholder, product name/SKU, price, availability, view/add action |
| Summary panel | line totals, discounts, tax, shipping, final total; server authoritative |
| Pagination | previous/next, current page, bounded number links, range and total when known |

Status tones: Draft/Cancelled neutral; Pending/On hold/Needs review amber; Approved/Completed/Paid/Received green; In progress/Sent/Shipped blue; Failed/Blocked/Overdue red; special categorization purple where useful. Use actual domain status labels (not a new universal status enum replacing them); maintain per-module mapping and test unknown status fallback. Keep category badges for transaction type distinct from semantic status. Status must always have readable text.

## 8. Data workbenches

Follow the list workbench reference in section 1.1. From top to bottom: page header; optional row of two to four KPI cards; then one panel holding the filter toolbar, the table running edge to edge, and the pagination row. Filters and results belong to the same panel. A creation form does not share the page with the list: the primary action opens it on its own page. Show entity and account names, not internal numeric IDs.

Standard list pages: title and primary Create action; optional 2–4 summary metrics when relevant; filter toolbar; responsive table; pagination. Support server-side sorting via allowlisted columns and direction, page size 25 default with 10/25/50/100 options, capped maximum; stable secondary ID sort; filter and sort state in URL, reset page when filters change; preserve when returning from detail where possible. No fetching all 100k rows into browser. Search input named and labeled, submit GET, explicit clear filters; distinguish no records from no matches. Date ranges validate start <= end. Bulk selection only where real batch service exists; clearly indicate whether selected rows or all filtered results are affected. Export CSV uses authorized same filters and existing export service; handle spreadsheet formula injection in exported text according to existing rules. Avoid pretending exports exist.

Table header sticky only inside an intentional scroll region; use `.table-responsive` for wide tables, not hide crucial data. Allow keyboard scrolling; label scroll region when necessary. Use `scope=col`, row headers if appropriate, aria-sort on sorted column only. Sorting link conveys next direction. Truncate long names with access to full value; no hover-only critical information. Row actions via explicit reference link or menu, not nested click handlers. Show totals in footer where semantically valid and label page vs entire filtered set. Right-align quantity, amounts, percentages; left-align descriptions; format dates consistently, unambiguous ISO or localized date with timezone for timestamps. Negative values explicit minus sign or accounting parentheses, consistent with app. Distinguish missing from zero. Preserve precision in financial detail.

## 9. Record detail, editing and business documents

Follow the record detail reference in section 1.1: page header with status pill and actions, a workflow stepper panel where the document has stages, then lines and details in the main column with summary and activity panels beside them.

Detail page: breadcrumb, title/reference and status, context (entity, customer, date), action row, responsive two-column overview (main 8/12, summary/activity 4/12), tabs or linked subsections for lines, related records, history and notes. On mobile stack summary below primary content. Include a clear Back to list link, not browser-history-only navigation. Read-only fields use definition lists or text, not disabled inputs. Link related order/invoice/customer only when user can access it.

Create/edit pages: grouped fieldsets with legends; visible labels; required/optional guidance; 2–3 fields per desktop row only when sensible; single column mobile. Primary save, cancel, contextual secondary action. Use existing Spring MVC binding, Bean Validation and service validation. Error summary at top with links to affected inputs, inline errors `aria-invalid=true` and aria-describedby, retain entered values and rows on failure; never expose stack traces. Server recalculates totals and validates permissions, prices, stock, state and entity. Use POST/redirect/GET for success; preserve query context where safe. CSRF handling follows existing architecture. Prevent duplicate submission client-side as enhancement only; rely on server idempotency for financial and inventory operations. On back/refresh don't resubmit. Handle optimistic conflict by showing actionable reload/review message, never silently overwrite.

Line item editor for quotations/orders/invoices/purchase orders/BOM: product lookup, SKU, description, quantity/unit, price/currency, discount, tax, line total, remove/add row; keyboard navigable and server-validated. Use server endpoints for lookup/preview if available; clearly label preview as estimate, not final posting. No JS floating-point accounting; final calculations from Java BigDecimal. Support non-JS submission for adding/removing lines or document fallback, and stable field indexes/row identifiers. Confirm destructive or irreversible actions with reference, effect and consequences; use explicit action verbs (Post invoice, Reverse journal, Cancel order), not generic OK. Posted accounting documents remain read-only except approved corrective operations. No UI direct repository mutation. Print invoice/quote/order/packing list with clean white theme, legal entity details, customer, document reference, line table, tax and total, page-break rules; hide app chrome, no browser-generated fake statutory compliance. Use monochrome mark; never use dark theme for printed invoices.

## 10. Module-specific page inventory

Implement pages as corresponding module functionality becomes available. All listed pages reuse the shell and components; this is a presentation backlog, not permission to invent business operations beyond original specs. Provide at least the following page families where supported:

| Module | Key screens |
|---|---|
| Platform | entity/persona switcher, settings, user list/detail, audit log, About |
| CRM | customer/supplier workbench, contact detail, lead pipeline, opportunity detail, activity timeline |
| Catalog | SKU list, product detail, variant matrix, categories, bundles, parts explorer |
| Pricing | price lists, tier rules, promotions, tax and FX settings, price simulation with explanation |
| Accounting | chart of accounts tree, journal list/detail/entry, trial balance, balance sheet, P&L, periods |
| Inventory | stock overview, warehouse/bin view, stock movements, reservations, transfer, count, valuation |
| Procurement | requisition, tender comparison, PO list/editor, receipt, supplier performance |
| Quotations | quote list/editor, revision comparison, approval timeline, print preview, conversion |
| Sales | order workbench/detail/editor, backorders, partial fulfillment, commissions, cancellation |
| Fulfillment | picking queue, pick list, packing, shipment detail, delivery, returns |
| Receivables | invoice workbench/editor/detail, aging, payment allocation, credit note, collections |
| Payables | supplier invoice workbench, three-way match comparison, discrepancy review, payments |
| Treasury | bank accounts, statement imports (local), reconciliation split view, cash forecast, FX |
| Manufacturing | BOM tree, production orders, material requirements, capacity, work order, progress |
| Quality | inspections, checklist, nonconformance, quarantine, disposition, recall traceability |
| Service | ticket queue, ticket timeline, warranty, repair work order, technician schedule |
| Projects | portfolio, project overview, tasks, milestones, budget vs actual, timesheets |
| Workforce | employee directory, shifts, leave requests, approvals, simulated payroll |
| Assets | asset register, asset detail, depreciation schedule, acquisition/disposal |
| Subscriptions | plans, recurring contracts, renewal queue, billing schedule, proration preview |
| Storefront | category browse, product detail, cart, checkout, confirmation, order history |
| Risk | risk register, credit exposure, supplier risk, alert detail, scenario comparison |
| Workflow | inbox, approval detail, process timeline, failed operation review |
| Reporting | executive dashboard, report index, date/entity filters, drilldowns, exports |
| Demo data | profile status, safe reset/seed instructions or authorized existing controls |

Specialized UI: three-way match table compares PO/receipt/invoice per line, highlights discrepancies with text; bank reconciliation two lists and explicit match/unmatch action, remaining difference displayed; BOM expandable hierarchy with quantities and cycle errors from domain; trial balance and journal show debit/credit totals and difference; workflow inbox filters by assignee/status/due; Kanban optional for CRM with keyboard-accessible alternatives, no drag-only operations; calendar optional with list view; the online shop uses the same shell as every other module. Store checkout simulated locally, no real card data or real payment service. Clearly indicate simulation. Product images use supplied/local assets or generated category illustrations, never remote URLs. Avoid making image sourcing a blocker.

## 11. Charts and visualizations

Use locally bundled existing chart library if present and compatible, or small SVG rendering from server-provided datasets; no network dependency. Do not introduce a complex charting framework just for sparklines. Line charts show time and labeled scale, bars start at zero unless clearly explained, donut shows total and legend, negative values use appropriate diverging bars rather than pie. Draw lines 2.5px wide with ringed point markers and a fill fading from 35% to transparent; gridlines in `--ks-border`, axis labels in `#b6c0cd`; bars 14px high with a 4px radius on a `--ks-surface-hover` track; donuts with a thick ring, small gaps and the total in the center. Color sequence blue, teal, green, amber, purple, neutral; reserve red for negative/overdue meanings. Use distinct line styles/markers where color could be ambiguous. No 3D, no animation needed; honor prefers-reduced-motion. Charts resize via responsive SVG viewBox or library resize API; maintain readable labels and avoid clipping. Provide a text summary and accessible data table or disclosure with same values; tooltips not sole data source. No misleading axis comparisons, no fabricated points, no division by zero. Use actual data, clear period labels, currency/units, exact values in table. Format abbreviated chart ticks only; details full precision. Escape labels; avoid unsafe HTML tooltip renderers.

## 12. Accessibility, responsiveness and resilience

Target WCAG 2.2 AA principles without claiming certification. Semantic header/nav/main/aside/footer, one h1, logical headings, skip-to-content link, keyboard access, visible focus, labels, accessible names, live regions for dynamic status only, error summary. Focus management for dialogs/offcanvas; no keyboard traps; focus not obscured by sticky bars. Touch targets ideally >=44px on mobile, at least 24px or sufficient spacing under WCAG exceptions. Test at widths 360, 768, 1024, 1440, 1920 and 200% zoom; no horizontal page overflow except purposeful scroll areas. Text wraps and table controls remain usable. Use CSS media queries, not user-agent detection. Keep animations subtle and honor reduced motion. Do not auto-dismiss critical messages. Provide 403, 404, 409/conflict and 500 pages with safe messages, navigation and reference/correlation ID if supported, no stack traces. Offline means local server running with internet disconnected; all assets must still load. Do not promise operation when local server is down.

## 13. Testing and verification

Preserve original `./mvnw clean verify` gate and all existing coverage requirements. Add JUnit/MVC integration tests for representative route in every implemented module, authorized/unauthorized entity and persona, correct view/fragment resolution, rendered title/current nav, form error retention, status badges, pagination/filter state, real action redirects, unavailable/zero values, escaped hostile strings, CSRF where configured, and no broken local asset URLs. Test dashboard aggregates against known fixtures and drill-down filters; chart/table totals match. Test keyboard and responsive behavior manually using checklist below or existing browser test harness. If no browser automation exists, optional Java Selenium test profile with locally installed browser; do not make downloads or external browser dependencies mandatory for default build. Clearly distinguish automated tests from manual inspection. Add actual module-path distribution smoke test that fetches rendered page, CSS/JS/SVG assets and one feature view, checks MIME types, named modules and no external network references. Do not use classpath-only success as proof. Validate SVG/XML well-formedness and inspect assets visually. Add no meaningless tests tightly coupled to markup ordering or exact class names unless testing a documented visual contract. Test server-side security even if UI hides actions. Test JavaScript enhancement where feasible; no claim of execution if not run.

Manual acceptance checklist:

- Dashboard at 1440/1920 placed side by side with its reference: same hierarchy, palette, depth, icons, banner and density, with no cropped values.
- One list and one record page per module placed side by side with the workbench and record references; differences are explained by content, not styling. At 360/768 no page overflow; offcanvas works.
- Sidebar expanded/collapsed, active group and link, entity switch, persona menu, search keyboard shortcut and escape, help/notifications are real or honestly omitted.
- Open representative CRM, sales, inventory, accounting and storefront pages; same shell, spacing, buttons, tables, forms and states.
- Create or edit a record, trigger validation, correct and save, navigate back with filters retained; financial action uses actual server path.
- Check zero/empty/error/unavailable/large values, very long names, non-ASCII text, negative totals, different currencies, denied access.
- Use keyboard only to navigate, open/close dialog and mobile menu, submit form, read chart equivalent. Check focus, contrast and 200% zoom.
- Print representative invoice and quote: readable white document, no sidebar or clipped rows.
- Disable external internet, reload local app; verify assets, icons, logo, charts. Disable JS and verify core list/detail/forms remain usable or explicit fallback is available.
- Launch packaged named-module distribution from a clean temporary data directory; verify dashboard and shared assets. Run original test suite, record actual results.

## 14. Execution stages and deliverables

The shell, tokens, fragments, gallery and a first dashboard exist. [REQ-0001](requirements/REQ-0001-visual-design.md) sets the remaining scope and delivery order: foundations and shared components first, then the shell on every page, then the dashboard and the module pages. Demonstrate each component state in the component gallery (`/ui-gallery`), clearly labeled as examples, before using it on module pages. Implement the UI of a new feature alongside that feature, not as empty stubs.

Capture actual screenshots at representative widths if a browser is available; save under docs/screenshots and label actual versus mockup. Never manufacture screenshots as test evidence.

Update `.github/copilot-instructions.md` to reference this specification; update `docs/implementation-status.md` with completed screens, routes, missing dependencies, actual verification and next slice. Write `docs/ui-design-system.md` (tokens and fragments with examples), `docs/ui-navigation.md` (routes/roles), `docs/ui-testing.md` (automated/manual checks), and update user guide and asset notices. Document Java presentation types and methods with useful Javadoc consistent with architecture; add comments to non-obvious CSS/JS and fragment contracts. Keep source straightforward, no deliberate bad code, no premature Gang of Four pattern exercises. Do not refactor domain architecture as a side effect of visual work.

Acceptance: actual local application, coherent brand, shared dark theme, meaningful data, usable workflows, no external assets, no broken routes, unchanged business behavior, green tests, verified named-module packaging. Report files changed, screenshots if actually captured, commands and real results, unresolved blockers and deviations. Stop at a green checkpoint if context is exhausted; record next action. Do not claim completion for unimplemented screens. Never push without authorization.
