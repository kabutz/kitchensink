<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP UI design system

AI-generated educational example. Not production software.

The UI follows `specs/30-ui-design.md` and the supplied design references. The
shared Thymeleaf layout, navigation fragments, local assets and UI conventions
are owned by `erp-platform`; app and feature modules own their pages.

## Theme and assets

The default page theme is dark (`data-bs-theme="dark"`). CSS variables in
`erp-platform/src/main/resources/static/kitchensink/css/ks-theme.css` are the
canonical color, radius, spacing and layout tokens. Components should consume
these variables rather than introduce arbitrary colors. Bootstrap 5.3.8 remains
the only UI framework and is served from the existing local WebJar. System
fonts are used; no fonts, scripts, analytics or images are loaded from a CDN.

The supplied `kitchensink-mark.svg`, `kitchensink-icon.svg`,
`kitchensink-monochrome.svg` and `kitchensink-duck.svg` are copied unchanged
from `specs/ui-assets/` to the platform's local static image directory. Keep
their provenance and SVG format when using them. The external SVG sprite at
`/kitchensink/icons/sprite.svg` contains the small set of local outline icons.

The notification count uses `--ks-on-notification: #0b1220` on the existing
`--ks-danger: #ef4444` fill. This badge-specific foreground provides 4.975:1
text contrast without changing shared danger styling. The fill itself defines
the badge edge: 4.975:1 against the normal topbar (`#0b1220` composited over
the page background), and 3.809:1 against the hovered button (`#1d2b3d`).

## Shared fragments

Templates use the platform layout fragment with explicit values:

```html
<html th:replace="~{platform/layout :: page(
    'Executive Dashboard', 'dashboard', ${actor}, ${currentPersona}, ${selectedEntity},
    ${entities}, ${personaChoices}, ${unreadCount}, ~{::#page-content})}">
```

The layout expects the page title, active navigation key, current local actor,
selected legal entity, available entity/persona choices, unread notification
count and a page-content fragment. `actor` is a local teaching persona, not an
authenticated user. Entity and persona selector forms post to the existing
platform routes.

`platform/fragments/components.html` exposes:

| Fragment | Parameters | Purpose |
| --- | --- | --- |
| `pageHeader` | `title`, `subtitle`, `eyebrow` | Consistent page title and supporting text |
| `alerts` | `error`, `message` | Escaped error/status messages with semantic roles |
| `statusBadge` | `label`, `tone` | Status label; tone is restricted to known CSS variants |
| `metricCard` | `title`, `value`, `description`, `tone` | KPI presentation without computing business values |
| `emptyState` | `title`, `message`, `actionUrl`, `actionLabel` | Empty/unavailable state with optional navigation |
| `fieldErrors` | `fieldId`, `errors` | Escaped field-level validation messages with an accessible error region |
| `pagination` | `currentPage`, `totalPages`, `previousUrl`, `nextUrl`, `rangeText` | Bounded previous/next navigation; URLs are supplied by the server |

`UiComponentRenderingWebTest` verifies these contracts in rendered Thymeleaf
output: empty field errors and single-page pagination are omitted; populated
validation messages, badge labels and pagination range text are escaped. The
pager renders only the supplied links at the first and terminal pages, both
links on an interior page, and the current page; known badge tones map to their
CSS variants while unknown tones fall back to neutral.

Use ordinary Bootstrap forms and tables for page-specific workflows. Do not use
generic metadata-driven form or table engines. Render record content with
`th:text`; never render business data as raw HTML. Only use the `metricCard`
fragment for values supplied by an authorized server-side reporting contract.

## Feature-module page chrome

The existing feature controllers return standalone templates with their own
page-specific model contracts. These views share a platform-owned brand header
without changing their routes, forms or server-side behavior:

```html
<div th:replace="~{platform/fragments/module-header :: moduleHeader}"></div>
<main id="page-main" tabindex="-1">
  <!-- Existing module-owned page content -->
</main>
```

The fragment provides the local compact mark, KitchenSink ERP wordmark,
Dashboard, Platform Workspace and About links, and a keyboard skip link. It
does not imply that unavailable features exist or replace module authorization.
Standalone feature page templates declare the dark Bootstrap theme, responsive
viewport and local `ks-theme.css`, `ks-components.css` and
`ks-module-pages.css` in that order. The latter provides shared page typography,
responsive spacing, table/form treatments and print colors; module-specific
content remains in its owning template. Dedicated print views hide the
navigation and use a white document background.

Unwrapped tables in both the full shell and standalone feature pages scroll
within their own width at viewport widths up to 991.98px when their content
does not fit. The local script adds keyboard focus and a useful accessible name
only while the table actually overflows; these attributes are removed again
when the viewport or content no longer requires scrolling. Tables already
inside `.table-responsive` keep their existing behavior.

## Layout and accessibility

Desktop uses a 248px sidebar, 64px sticky top bar and fluid content region. The
sidebar collapses to 72px and becomes a Bootstrap offcanvas below 992px. At
992–1199px it defaults to the compact form. The local script persists only the
cosmetic collapsed preference. The shell includes a skip link, semantic
navigation/main/footer, visible focus, native disclosure controls, reduced
motion support and small-screen layouts. The sidebar toggle identifies its
controlled navigation and keeps `aria-expanded` synchronized with the desktop
collapsed preference and mobile offcanvas state. Print styles switch to a white
page and hide application chrome.

## Current dashboard boundary

The dashboard uses the selected platform entity/persona, the entity display
timezone and actual local notifications. Sales, inventory valuation, receivables,
procurement pipeline, service, risk, reporting charts, workflow tasks and
storefront data are not represented by reporting contracts in the application;
their dashboard cards state that they are unavailable. Do not replace these
states with fixture metrics. The `/ui-gallery` route is the only place for
fictional component examples and labels them as educational examples.
