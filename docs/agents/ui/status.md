# UI agent status

AI-generated educational example. Not production software.

## Checkpoint

- Branch: `feature/ui`
- Starting commit: `67c2f4bac8e044ed2c7b136c25f90cd9f7cadcf1`
- Earlier UI shell fix: `acae8ceac8b921b4fc9e000bab4990b00a607634`
- Shared standalone-page styling commit: `3a033f2`
- Current branch integration point: `7eeb962`
- State: PARTIAL; shared look and feel is applied to standalone pages and reactor verification passes, while browser-based visual acceptance remains pending.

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
- Browser/responsive/keyboard/zoom/print/offline visual checks were not performed; no screenshots were captured. The available `chrome-devtools` CLI could not start under the installed Node.js 18.17.0 because its `/v` regular-expression flag is unsupported.

## Next action

Repeat browser checks after making a supported Node runtime available. Keep
dashboard values unavailable until real reporting contracts are published;
feature templates retain their own page models and authorization.
