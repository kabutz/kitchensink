# UI agent handoff

AI-generated educational example. Not production software.

## Shared presentation contract

**AVAILABLE** in the existing UI docs and `erp-platform` resources:

- Layout: `platform/layout :: page(title, activeNav, actor, currentPersona, selectedEntity, entities, personaChoices, unreadCount, content)`.
- Components: `platform/fragments/components.html` exposes `pageHeader(title, subtitle, eyebrow)`, `alerts(error, message)`, `statusBadge(label, tone)`, `metricCard(title, value, description, tone)` and `emptyState(title, message, actionUrl, actionLabel)`.
- Resource paths: `/kitchensink/css/ks-theme.css`, `/kitchensink/css/ks-shell.css`, `/kitchensink/css/ks-components.css`, `/kitchensink/css/ks-print.css`, `/kitchensink/js/shell.js`, `/kitchensink/icons/sprite.svg` and `/kitchensink/img/kitchensink-{mark,icon,monochrome,duck}.svg`.
- Rendering conventions: use server-rendered values and `th:text` for record content; provide `activeNav` explicitly; use only implemented routes; keep example data labeled; do not make reporting values in the browser.
- Details and examples: `docs/ui-design-system.md`, `docs/ui-navigation.md` and `docs/ui-testing.md`.

No platform Java navigation or asset-serving change is requested. No domain API,
dependency, migration or root registration change is proposed. Dashboard
reporting/task/storefront metrics remain dependent on contracts from Integration
and the owning modules; do not add placeholder production values or routes.

## Checkpoint

- Verified UI fix: `acae8ceac8b921b4fc9e000bab4990b00a607634`.
- Worktree: `/Users/heinz/git/kitchensink-ui`, branch `feature/ui`.
- Test/build evidence and browser-check limitation: `docs/agents/ui/status.md`.
- Review/merge order: preserve the UI implementation commit, then its status and
  handoff update; feature-module template changes require owner handoff first.
