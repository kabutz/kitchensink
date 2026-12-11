# UI agent handoff

AI-generated educational example. Not production software.

## Shared presentation contract

**AVAILABLE** in the existing UI docs and `erp-platform` resources:

- Layout: `platform/layout :: page(title, activeNav, actor, currentPersona, selectedEntity, entities, personaChoices, unreadCount, content)`.
- Standalone-page chrome: `platform/fragments/module-header :: moduleHeader`, providing the compact brand, working global links and keyboard skip link without requiring shell context.
- Components: `platform/fragments/components.html` exposes `pageHeader(title, subtitle, eyebrow)`, `alerts(error, message)`, `statusBadge(label, tone)`, `metricCard(title, value, description, tone)` and `emptyState(title, message, actionUrl, actionLabel)`.
- Standalone-page styles: `/kitchensink/css/ks-module-pages.css`; all 112 standalone page templates load it after the shared theme and component styles.
- Resource paths: `/kitchensink/css/ks-theme.css`, `/kitchensink/css/ks-shell.css`, `/kitchensink/css/ks-components.css`, `/kitchensink/css/ks-print.css`, `/kitchensink/js/shell.js`, `/kitchensink/icons/sprite.svg` and `/kitchensink/img/kitchensink-{mark,icon,monochrome,duck}.svg`.
- Rendering conventions: use server-rendered values and `th:text` for record content; provide `activeNav` explicitly; use only implemented routes; keep example data labeled; do not make reporting values in the browser.
- Details and examples: `docs/ui-design-system.md`, `docs/ui-navigation.md` and `docs/ui-testing.md`.

No platform Java navigation or asset-serving change is requested. No domain API,
dependency, migration or root registration change is proposed. Dashboard
reporting/task/storefront metrics remain dependent on contracts from Integration
and the owning modules; do not add placeholder production values or routes.

## Checkpoint

- Earlier verified UI shell fix: `acae8ceac8b921b4fc9e000bab4990b00a607634`.
- Standalone-page styling and fragment adoption were committed as `3a033f2`; the current `feature/ui` branch integration point is `7eeb962`.
- `JAVA_HOME` set to Amazon Corretto 25.0.4.1 for `./mvnw -B clean verify`: 205 Surefire and 12 Failsafe tests passed, with no failures, errors or skips.
- Responsive screenshots are captured in `docs/screenshots/`; the remaining interaction, zoom, print and offline checks are listed in `docs/ui-testing.md`.
- Worktree: `/Users/heinz/git/kitchensink-ui`, branch `feature/ui`.
- Test/build evidence and browser-check limitation: `docs/agents/ui/status.md`.
- The standalone styling changes do not alter domain logic, module routes,
  authorization or feature forms. The full entity/persona shell remains
  unavailable to those controllers because they do not publish its context.
- Dashboard reporting values remain blocked on published contracts. The
  existing UI-profile H2 database also needs Core/Integration triage: Flyway
  validation reports unapplied resolved migration `05002`. It was preserved;
  browser checks used a separate fresh database. See `docs/ui-testing.md` and
  `docs/agents/ui/status.md` for exact verification and remaining acceptance.
