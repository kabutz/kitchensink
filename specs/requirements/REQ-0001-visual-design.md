<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# REQ-0001: Make the whole application look like the approved mockups

AI-generated educational project. Not production software.

## Outcome

Every screen of KitchenSink ERP has the polished look of the approved mockups: deep navy surfaces, softly lit tinted cards, teal highlights, icons throughout and the kitchen scene on the dashboard. Students and instructors see one coherent product, whichever module they open.

## Current behavior

Inspected at `origin/master` `9e65ece8dbe64b84153b290d7e7113bcfe5017ab`, from templates, stylesheets and the screenshots in `docs/screenshots/`.

- The navy palette, a shell with sidebar and top bar, basic shared fragments and a component gallery exist (issues #251, #252, #253, #255).
- Only 13 page templates use the shell. 138 templates in 20 modules use a reduced header with three links, so most screens have no sidebar, company selector, persona menu or notifications.
- Manufacturing, Service and Reporting have working pages but no sidebar entry.
- Module pages are mostly unstyled headings, forms and tables placed directly on the background. Some show internal entity IDs, and several put creation forms below the list.
- Dashboard cards are nearly uniform navy with a thin colored edge and no icons or sparklines. There are no charts. The header shows only a flat drawing of the duck, and the sidebar a simplified sink. Most metrics read "Not available".
- In the latest dashboard screenshot, the icons in the Workspaces panel are black on navy and almost invisible.
- The icon set has 18 symbols, so different modules share the same icon.
- Specification 30 itself asked for restraint (system fonts, minimal tints, no kitchen scene) and had no full-size reference for module pages.

## Required behavior

Specification 30, as amended with this requirement, defines the details.

1. **REQ-0001-R1, visual system.** All screens use the tokens, typeface, surfaces, color meanings, icons and motion limits of section 4.
2. **REQ-0001-R2, one shell.** Every HTML page appears in the full shell with the current module highlighted, subject only to the exceptions in section 5. Every module with implemented pages has a sidebar entry, including Manufacturing, Service and Reporting. Switching entity or persona works from any page.
3. **REQ-0001-R3, icons.** Every navigation entry, module page header, panel and KPI card has an icon as described in section 4.5, visible on its background.
4. **REQ-0001-R4, dashboard.** The dashboard follows its mockup and section 6: banner, tinted KPI cards, the two panel rows, then the existing ledger statements.
5. **REQ-0001-R5, honest data.** Figures, trends and comparisons come only from authorized read contracts. A metric with no source gets no card and is named in the line below the strip. Mockup figures never appear in the application outside the labeled gallery.
6. **REQ-0001-R6, charts.** Sales trend, inventory by category and receivables aging are drawn as in section 11, each with its values available as text or a table.
7. **REQ-0001-R7, workbenches.** Every module list page follows the workbench reference and section 8.
8. **REQ-0001-R8, records.** Every detail and edit page follows the record reference and section 9.
9. **REQ-0001-R9, unchanged behavior.** Routes, permissions, validation, transactions, accounting and stock effects stay as they are. Moving a creation form to its own page may add a route that displays the form; the operation it submits to is unchanged.
10. **REQ-0001-R10, local and accessible.** All assets are served locally from the packaged application. Sections 12 and 13 apply in full, including the widths, keyboard use, contrast and print rules.

## Worked example

Mira Keller opens Sales Orders for Everything But the Kitchen Sink Ltd. The sidebar shows Sales Orders highlighted in teal under Customers & Sales. The page header has the cart tile, the title and a teal "New order" button. A single panel holds the filters and the orders; SO-010456 for Harbour & Hearth Hotels shows EUR 72,300.00, right-aligned, and a blue "In fulfilment" pill.

She opens the order. The stepper shows Quoted and Confirmed in teal and Fulfilment in blue. Three lines of 38,700.00, 30,320.00 and 3,280.00 total 72,300.00; the summary adds 21% VAT of 15,183.00 for a total of EUR 87,483.00.

The record reference image shows this order. Names and figures are fictional, and statuses shown in the application remain each module's own.

## Impact

| Area | Owning role | Effect |
|---|---|---|
| Tokens, typeface, icons, shared fragments, charts, gallery | UI | New and revised shared presentation |
| Shell information for every page | Core, with UI | Entity, persona and notification context must be available to pages of all modules without each module having to supply it. Core proposes the contract |
| Dashboard metrics and series | Integration (Reporting) | Read-only contracts for metrics whose sources exist; definitions in section 6 |
| Module pages | Each module's owning role | Presentation of its own templates |
| Independent verification | QA | Visual, accessibility and behavior regression evidence |

- **Dependencies:** no new module dependencies are expected, and the module graph stays acyclic. Inter is the only new third-party material; its license (OFL-1.1) must be recorded in the third-party inventory and notices.
- **Data:** no migrations, journals or stock effects.
- **Documentation:** UI design system, navigation and testing documents, and screenshots, are updated by the roles that own them.
- **Amended by this PR:** `specs/30-ui-design.md`, with new artwork in `specs/ui-assets/` and references in `specs/ui-reference/`.

## Acceptance criteria

1. Screenshots of the dashboard, and of one list and one record page per module, at 1440px beside their references show the same hierarchy, palette, depth and icons (R1, R3, R4, R7, R8).
2. A check across all page templates finds none outside the shell except the exceptions in section 5; each page marks exactly one current navigation entry (R2).
3. From a list page in each module, switching entity and persona succeeds and the page shows only data the new context may see (R2, R9).
4. With no reporting source connected for a metric, its card is absent and its name is listed as not yet reported; with a source and a true zero, the card shows zero (R5).
5. Chart totals equal the sum of their displayed categories and the linked detail page, for a known fixture (R5, R6).
6. Text contrast is at least 4.5:1 and icon and control contrast at least 3:1, measured on the final composited colors (R10).
7. At 360, 768, 1024, 1440 and 1920px, and at 200% zoom, no page overflows horizontally outside intentional scroll areas, and all actions are reachable by keyboard (R10).
8. The packaged module-path application serves every stylesheet, font, image and icon with external network access disabled (R10).
9. Existing behavioral tests pass with unchanged business expectations (R9).

## Exclusions

- A light theme, other than the existing light print views.
- New business operations, statuses or metric definitions.
- Global search results. The search control keeps its current honest unavailable state until search is planned separately.
- Product photographs and ratings.
- A frontend framework, build chain or charting framework.

## Decisions and assumptions

The owner asked for the application to look like the three supplied mockups. These points are settled by merging this requirement:

- **Artwork.** The owner supplied a new sink logo, duck and kitchen scene, generated with ChatGPT in the style of the mockups. They replace the simpler logo and duck drawings. The compact icon and the single-color print mark stay as SVGs because detailed artwork is unreadable at those sizes.
- **Typeface.** Inter, as named in the mockups, is bundled locally instead of relying on system fonts.
- **Unavailable metrics.** They are listed in one line rather than shown as a row of empty cards.

Assumptions:

- The grouped sidebar stays. The mockups list 15 modules; the application has more entries than fit comfortably in one flat list.
- The top bar stays 64px and the sidebar 248px, between the differing values in the mockups.
- The two added reference images are the Architect's extension of the mockups to module pages.

## Suggested delivery order

1. Foundations: tokens, typeface, surfaces and the full icon set, shown in the gallery. Fix the invisible icons here.
2. Shared components: page header, KPI card, panel, toolbar, table, status pill, pagination, stepper, timeline, summary, form states and chart drawing.
3. Shell information available to every page; this can proceed alongside 1 and 2.
4. Dashboard layout and banner, using the metrics that already have sources.
5. Read contracts for the remaining dashboard metrics and series, one at a time, each followed by its card or chart.
6. Module pages, one module or coherent page group at a time. Sales first, as the example for the others, then the rest in parallel by owning role.
7. Independent QA of each group as it lands, then a final consistency, accessibility, offline and print review.
