# UI agent handoff

AI-generated educational example. Not production software.

## Shared presentation contract

**AVAILABLE** in the existing UI docs and `erp-platform` resources:

- Layout: `platform/layout :: page(title, activeNav, actor, currentPersona, selectedEntity, entities, personaChoices, unreadCount, content)`.
- Standalone-page chrome: `platform/fragments/module-header :: moduleHeader`, providing the compact brand, working global links and keyboard skip link without requiring shell context.
- Components: `platform/fragments/components.html` exposes `pageHeader(title, subtitle, eyebrow)`, `alerts(error, message)`, `statusBadge(label, tone)`, `metricCard(title, value, description, tone)` and `emptyState(title, message, actionUrl, actionLabel)`.
- Standalone-page styles: `/kitchensink/css/ks-module-pages.css`; the earlier 112 standalone page templates load it after the shared theme and component styles. Newly integrated Assets, Projects, Workforce and Storefront pages compose the full platform shell.
- Resource paths: `/kitchensink/css/ks-theme.css`, `/kitchensink/css/ks-shell.css`, `/kitchensink/css/ks-components.css`, `/kitchensink/css/ks-print.css`, `/kitchensink/js/shell.js`, `/kitchensink/icons/sprite.svg` and `/kitchensink/img/kitchensink-{mark,icon,monochrome,duck}.svg`.
- Rendering conventions: use server-rendered values and `th:text` for record content; provide `activeNav` explicitly; use only implemented routes; keep example data labeled; do not make reporting values in the browser.
- Details and examples: `docs/ui-design-system.md`, `docs/ui-navigation.md` and `docs/ui-testing.md`.

No platform Java navigation or asset-serving change is requested. No domain API,
dependency, migration or root registration change is proposed. The shared
sidebar and dashboard now expose the confirmed entry routes for newly integrated
modules. Dashboard reporting/task metrics remain dependent on contracts from
Integration and the owning modules; the implemented Storefront is linked as a
destination without embedding unverified metrics.

## Checkpoint

- Earlier verified UI shell fix: `acae8ceac8b921b4fc9e000bab4990b00a607634`.
- Standalone-page styling and fragment adoption were committed as `3a033f2`; this checkpoint starts from integration point `5f75c44`.
- Navigation reconciliation and UI test updates are committed as `570b44d4102544b93309c8e068c0d544b75e0c38`.
- `JAVA_HOME` set to Amazon Corretto 25.0.4.1 for the current `./mvnw -B clean verify`: 301 Surefire and 13 Failsafe tests passed, with no failures, errors or skips.
- Responsive screenshots are captured in `docs/screenshots/`; the remaining interaction, zoom, print and offline checks are listed in `docs/ui-testing.md`.
- Worktree: `/Users/heinz/git/kitchensink-ui`, branch `feature/ui`.
- Test/build evidence and browser-check limitation: `docs/agents/ui/status.md`.
- The standalone styling changes do not alter domain logic, module routes,
  authorization or feature forms. The older standalone controllers do not
  publish the full entity/persona shell context; newly integrated
  Assets/Projects/Workforce/Storefront views already compose that shell.
- Dashboard reporting values remain blocked on published contracts. The
  existing UI-profile H2 database also needs Core/Integration triage: Flyway
  validation reports unapplied resolved migration `05002`. It was preserved;
  browser checks used a separate fresh database. See `docs/ui-testing.md` and
  `docs/agents/ui/status.md` for exact verification and remaining acceptance.
- Review order: the navigation reconciliation is UI-only and can be reviewed
  after the shared presentation changes; it requires no Core registration or
  domain API follow-up.
