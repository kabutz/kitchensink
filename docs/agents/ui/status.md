# UI agent status

AI-generated educational example. Not production software.

## Checkpoint

- Branch: `feature/ui`
- Starting commit: `67c2f4bac8e044ed2c7b136c25f90cd9f7cadcf1`
- Earlier UI shell fix: `acae8ceac8b921b4fc9e000bab4990b00a607634`
- Shared standalone-page styling commit: `3a033f2`
- Current branch integration point: `7eeb962`
- State: PARTIAL; shared look and feel is applied to standalone pages and reactor verification passes. Responsive visual smoke is recorded; broader interaction, zoom, print and offline acceptance remain pending.

## Inventory

| Scope | State | Evidence / boundary |
| --- | --- | --- |
| `erp-platform` shared presentation | PARTIAL | Shared layout, fragment contracts, navigation, local SVGs and theme are present. This checkpoint keeps the real notification link visible at small widths and uses the documented system-font stack. |
| `erp-app` presentation | PARTIAL | `/dashboard`, `/ui-gallery` and `/about` are implemented. The dashboard uses platform context and notifications; unavailable reporting, task and storefront data are not fabricated. |
| Feature-module page styling | PARTIAL | The 112 standalone app and feature templates use shared local branding, design tokens, responsive styling and skip navigation. Feature-owned routes/forms remain intact; templates do not use the full entity/persona shell because their controllers do not publish its context. |
| Reporting-backed dashboard | BLOCKED | No published reporting contracts for dashboard metrics, tasks or storefront values. Keep those states unavailable until owners publish APIs. |

The shared fragment contract is documented in `docs/ui-design-system.md`; routes
and ownership are in `docs/ui-navigation.md`. The compact standalone-page
fragment is `platform/fragments/module-header :: moduleHeader`. No Java route,
asset-serving, dependency, migration or domain API changes were needed.

## Changes and verification

- `erp-platform/src/main/resources/static/kitchensink/css/ks-shell.css`: no longer hides the implemented notifications route at phone widths.
- `erp-platform/src/main/resources/static/kitchensink/css/ks-theme.css`: uses the documented system-font stack.
- `erp-platform/src/main/resources/META-INF/kitchensink/templates/platform/fragments/module-header.html` and `erp-platform/src/main/resources/static/kitchensink/css/ks-module-pages.css`: shared standalone-page chrome and styling.
- `erp-app/src/test/java/org/kitchensink/erp/app/UiWebTest.java`: asserts the rendered shell exposes `/notifications`, a real feature route renders the shared header, and the theme asset is served.
- `./mvnw -B -pl erp-app -am -Dtest=UiWebTest -Dsurefire.failIfNoSpecifiedTests=false test` — 4 tests, 0 failures, 0 errors, 0 skipped.
- `JAVA_HOME=<Amazon Corretto 25.0.4.1> ./mvnw -B clean verify` — 205 Surefire tests and 12 Failsafe tests, 0 failures, 0 errors, 0 skipped.
- Chrome 158 responsive screenshots of the dashboard at 360, 768, 1024, 1440 and 1920 CSS pixels, plus CRM accounts at 1440, are saved in `docs/screenshots/`. Chrome device emulation measured document/body width as 360px at the 360px viewport, with no horizontal overflow at the checked viewports.
- Keyboard smoke: Tab focused the skip link and then navigation toggle with visible focus; mobile navigation opened, Escape closed it and focus returned to the toggle. Enter/Space activation, full keyboard flow, zoom, print documents, offline and no-JavaScript checks remain pending.
- The default UI profile database `data/kitchensink-ui.mv.db` fails Flyway validation because resolved migration `05002` has not been applied. It was preserved; visual checks ran against and removed a separate fresh worktree database. This needs Core/Integration migration-order triage rather than a UI migration workaround.

## Next action

Complete the remaining manual interaction/print/offline checks when feasible.
Keep dashboard values unavailable until real reporting contracts are published;
feature templates retain their own page models and authorization.
