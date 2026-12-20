<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Proposed shell-information contract for module pages

AI-generated educational example. Not production software.

**Status:** PROPOSED for exact-blob review by UI and Integration.
**Reviewed baseline:** `origin/master` `a1e76cc7be9e0b6dbb83ed26dc9f80ee765c3a6f`.
**Scope:** REQ-0001-R2 and `specs/30-ui-design.md` section 5. This document proposes a presentation contract only; it does not change application code, routes, permissions, validation or business behavior.

## Decision

Platform publishes the typed shell and navigation contracts. A single MVC model contributor at the application composition root supplies the shell context for rendered module pages. Module-owned providers contribute navigation metadata through Platform's public API; the application composes those providers. Module templates call the shared Platform layout with only page-specific title and content. They do not pass actor, persona, entity, navigation or notification values, and controllers do not assemble shell fields one page at a time.

Keep the MVC adapter in `erp-app`, which already owns Spring MVC and composes all modules. This lets Platform own the public types and resolution rules without making `erp-platform` depend on Spring MVC or any business module. The application adapter uses the existing Platform service and local-session behavior; it adds no first-party module edge.

## Proposed API and template entry point

The following signatures are illustrative public contracts, not implemented code:

```java
public interface ModuleNavigationContributor {
    List<NavigationEntry> navigationEntries(Actor actor);
}

public record NavigationEntry(
        String id,
        String moduleId,
        NavigationGroup group,
        int order,
        String label,
        String href,
        String iconKey,
        List<String> pageRoutePatterns) {}

public enum NavigationGroup {
    OVERVIEW, CUSTOMERS_SALES, OPERATIONS, FINANCE, PEOPLE_PROJECTS, MANAGEMENT, ADMINISTRATION
}

public record ShellContext(
        Actor actor,
        LocalPersona currentPersona,
        LegalEntity selectedEntity,
        List<LegalEntity> entities,
        List<LocalPersona> personaChoices,
        long unreadCount,
        String currentModule,
        NavigationEntry activeEntry,
        List<NavigationEntry> navigation) {}
```

The single application-level MVC bridge has the proposed shape:

```java
@ModelAttribute("shell")
ShellContext contributeShell(HttpServletRequest request, HandlerMethod handler);
```

It resolves the existing session actor/entity preference, gathers the module providers, and contributes the model only for HTML page views. Redirects, API/response-body handlers, CSV downloads and print views do not receive shell work. This bridge replaces repeated `Model.addAttribute` calls without adding shell parameters to each controller method.

The public API belongs in the already-exported `org.kitchensink.erp.platform.api` package. A module contributes immutable menu metadata from its existing Spring configuration as a `ModuleNavigationContributor` bean. `navigationEntries(actor)` returns only that module's entries visible to the supplied local actor under the module's existing presentation-visibility rules. Entries contain a stable ID, spec-defined group/order, text, an internal application href, a bundled sprite icon key, and explicit MVC page route patterns. Validate icon keys against the local sprite and require distinct recognizable icons within each navigation group as section 4.5 specifies; providers cannot supply markup, arbitrary resource URLs or authorization rules.

The app's one global MVC model contributor publishes one `ShellContext` under the `shell` key for HTML view responses. It resolves the request's registered MVC route to exactly one `NavigationEntry`, then derives `currentModule` from that entry. Normal pages without a match, duplicate IDs, duplicate route ownership, a dead landing href, or multiple matches are configuration/test failures; they do not silently render an unmarked or reduced-header page. Use registered route metadata, never substring matching on the request path.

The shared Thymeleaf entry point becomes `page(title, content)`. For example, a page template supplies its title and content fragment while the model supplies `shell`; the layout and its sidebar/top-bar fragments read shell fields from that model. The sidebar marks exactly the entry whose ID equals `shell.activeEntry.id` with `aria-current="page"`. Page controllers continue to add only their own page data. Existing nine-argument shell calls and per-controller shell-model helpers are removed as templates migrate.

## Shell context, permissions and failure behavior

- Resolve the actor and selected-entity preference using the existing local-demo session contract. Use `PlatformService.legalEntity(actor, id)` to validate the selected entity, `legalEntities` or the existing authorized entity search for choices, and the existing selectable-persona APIs for the local persona menu. Preserve the existing recovery behavior for a stale selection; validate the fallback under the resolved actor before rendering it.
- Derive the persona, entity list and unread count through existing Platform APIs for that actor and entity. Count only notifications returned by the authorized inbox query. The shell model contains the count, not notification bodies or unrelated module data. Retain the current local-demo identity behavior; it is not production authentication.
- Navigation visibility is a presentation filter, not authorization. Only show entries permitted for the current persona and backed by implemented routes, but keep every existing route/service authorization check authoritative. Hiding or showing a link must never grant access. Do not fetch records or infer access by querying another module's tables.
- Do not add information beyond what the current persona may see: selected entity and entity choices must be validated for that actor; menu entries must respect the current persona's visibility; notification count is actor/entity-scoped; and error copy must not expose internal exceptions or data. Persona switching continues to use the current local-demo choice mechanism.
- If a stored persona/entity can be recovered using the existing safe fallback, render the normal shell with that context and its existing user-facing notice. If no valid actor/entity shell context can be established, render the standalone safe error view without trying to build the shell, choosing an arbitrary privileged identity, or exposing partial context. An error response raised after shell context is available retains the shell. This is the only shell-less error case; the reduced `module-header` is not a fallback. Print views remain the separate section-5 exception.

## Navigation registrations and current route sets

Groups and order follow section 5 of `specs/30-ui-design.md`: Manufacturing, Quality and Service belong to Operations; Reporting belongs to Management. The landing href is a real GET view route and all remaining HTML page patterns for that entry are listed explicitly. Form commands that redirect are not page routes; form failures that return a view use the same entry as that view. CSV downloads are not pages. Print views remain outside the shell under the specification's print exception.

| Module entry | Landing href | Current/proposed HTML page route patterns and state |
|---|---|---|
| Manufacturing (`manufacturing`) | `/manufacturing/work-orders` | `/manufacturing/work-orders`, `/manufacturing/work-orders/{workOrderId}`, `/manufacturing/boms`, `/manufacturing/boms/explosion`, `/manufacturing/schedule`. |
| Quality (`quality`) | Proposed first landing route: `/quality/inspections` | There are no Quality MVC page handlers or HTML templates at the reviewed baseline. Do not publish this href or a visible entry yet. Register it only after the Quality owner supplies an implemented, authorized GET page; its route patterns must then enumerate the real pages, not this placeholder. The page families in section 10 (inspections, checklist, nonconformance, quarantine, disposition and recall traceability) are a presentation backlog, not live routes. |
| Service (`service`) | `/service/tickets` | `/service/tickets`, `/service/tickets/{ticketId}`, `/service/assets`, `/service/assets/{assetId}`, `/service/maintenance`, `/service/maintenance/{planId}`, `/service/rmas`, `/service/rmas/{rmaId}`. |
| Reporting (`reporting`) | `/reporting/project-margin` | `/reporting/project-margin`, `/reporting/financial-dashboard`, `/reporting/inventory-aging`, `/reporting/overdue-balances`. Print companions (`/reporting/project-margin/print`, `/reporting/financial-dashboard/print`, `/reporting/inventory-aging/print`, `/reporting/overdue-balances/print`) and `.csv` downloads do not use the shell. |

These patterns describe the integrated handlers at the reviewed baseline, not permission to add or change a route. A module provider registers only pages that exist in its delivered module. If a module has no implemented page, omit its entry (or render a clearly unavailable non-link only where the UI specification explicitly calls for that treatment); never emit a dead `href`. For an entry with several pages, each page route maps to the same stable entry ID. Its href must be an accessible, existing landing route for the current persona.

## Module graph and JPMS impact

No new first-party module dependency is proposed. `docs/module-dependencies.md` records that Platform depends only on Foundation and each listed feature module already depends directly on Platform; `erp-app` already composes the modules and imports their Spring configurations. The contracts therefore flow from Platform to its consumers, while Platform remains unaware of module implementations and UI. Feature modules add their provider bean to existing configuration and implement only Platform's exported API. The application-level MVC adapter uses Spring MVC already required by `erp-app`; no `spring.webmvc` edge is added to Platform. No `ServiceLoader`, new module, reverse dependency or cross-module persistence access is needed.

## Migration and regression coverage

1. Replace the reduced `platform/fragments/module-header` page wrapper in the 138 existing module templates with the shared `platform/layout` entry point. Move only the page title/content fragment into the call; keep each page's existing content, controller route, validation, form action and business data unchanged.
2. Register each module's navigation provider and explicit route patterns. Migrate the current 13 shell pages from the nine-argument fragment call to the same two-argument entry point, then remove duplicate controller-level shell model assembly. Leave API/download responses, print pages and the standalone shell-context-failure error view outside the page shell as specified.
3. Replace the manually maintained shell-page sample list in UI integration coverage with a packaged MVC/template inventory. Enumerate registered HTML view handlers from Spring's `RequestMappingHandlerMapping` across the composed modules, resolve each handler's view to its namespaced `META-INF/kitchensink/templates` resource, and compare every page route with exactly one registered navigation pattern. This must detect module pages absent from the shell rather than scan only `erp-app` resources or only the current 13 known pages.
4. For every enumerated normal page route, render a representative fixture and assert the shared shell, sidebar, top bar and footer are present; exactly one primary navigation link has `aria-current="page"`; its ID agrees with the resolved route; and no reduced module header is rendered. Exempt only print views and the standalone error view when shell context cannot be established. Include an authorized/unauthorized persona case and an entity switch case to prove shell context does not widen page data access.

The inventory test should fail when an HTML view has no template, a template page is not covered by a registered route, a page is outside the shared shell, an active route is ambiguous, or a route's href is not implemented. Keep behavioral tests for module services and routes unchanged; shell migration must not weaken or replace them. The current `UiWebTest` route examples remain useful smoke checks but are not a complete cross-module inventory.

## References

- `specs/requirements/REQ-0001-visual-design.md` (R2, R9, Impact and migration order)
- `specs/30-ui-design.md` (sections 5 and 10)
- `erp-platform/src/main/resources/META-INF/kitchensink/templates/platform/layout.html` and `platform/fragments/{sidebar,topbar,module-header}.html`
- `erp-app/src/main/java/org/kitchensink/erp/app/UiController.java` and `erp-app/src/test/java/org/kitchensink/erp/app/UiWebTest.java`
- `docs/module-dependencies.md`

## Correction after exact-blob UI and Integration reviews (PROPOSED)

This append-only correction addresses UI review #812 and Integration review #813 of the original blob `ca3ecbc89f956c5dbcaabb6c51154270ae40c2fd`. It supersedes the proposed `@ModelAttribute` bridge, per-provider visibility filtering, the old Quality-entry treatment, and the incomplete error/inventory/cut-over rules above. Earlier text remains as review history. This remains a documentation contract only: no API, application code, route, template, or migration is declared **AVAILABLE**.

### MVC bridge and route matching

Withdraw the `@ModelAttribute` example in “Proposed API and template entry point”: it cannot receive a `HandlerMethod` and runs before the handler, so it cannot tell whether the result is a page, redirect, or response body. The proposed bridge is an `erp-app` `HandlerInterceptor`, registered by an `erp-app` `WebMvcConfigurer`; Platform continues to own only framework-independent public types and rules.

`preHandle` receives the selected `HandlerMethod` after MVC mapping and before the controller runs. For a handler that may render a page, it normalizes the local persona/entity selection before the handler reads the session and retains that resolved selection for the request. It skips shell work for `@ResponseBody` methods or classes (including `@RestController`), `ResponseEntity` return types, non-HTML `produces` mappings such as CSV, `.csv` routes, and handlers marked `@StandalonePrintView`. The marker is a proposed runtime method annotation in `platform.api`, not a path-suffix convention. `postHandle` adds the single `shell` model attribute only when the handler produced a non-null `ModelAndView` with a logical view name that is neither `redirect:` nor `forward:` and is not a standalone print view.

Resolve a normal page’s navigation entry from `HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE`, not the request-URI string. Compare that Spring path-pattern string with the provider’s registered `pageRoutePatterns` by exact canonical equality, including the `{variable}` token and variable name; do not expand variables, compare sample IDs, or use substring/prefix matching. A normal rendered page must resolve to exactly one entry. A missing or duplicate match is a configuration/test failure, not a silently unmarked page. `/error` is the explicit exception described below.

### One shell assembler and session behavior

One proposed `ShellContextAssembler` in `erp-app` owns both selection normalization and shell assembly. It replaces `UiController.shellContext`/`addShellModel` and the duplicate identity/shell assembly in `HomeController`; controllers keep their page-specific model data and continue to resolve their own service actor from the normalized session. `shell.actor` must equal the `Actor` each module controller’s `actor(session)` resolves from that same session.

Retain the existing fallback semantics and notice text: an absent/non-string persona resolves as `viewer`; an unknown or inactive stored persona is reset to `viewer` with “The previously selected persona is no longer available; Viewer is selected.” A missing/non-numeric entity selection defaults to entity `1`; an entity unavailable to the resolved actor is reset in the session to `1L` with “The previously selected entity is no longer available; the default entity is selected.” If both stored selections require recovery, preserve the current entity-notice precedence. Add an optional `selectionNotice` to the proposed `ShellContext` so the shared shell renders the same notice once instead of maintaining separate `error` and `shellError` model fields.

An eligible read-only request can write `persona` and/or `entityId` to `HttpSession` when repairing an invalid stored selection, as the current controllers already do. This is an idempotent local-selection repair only: it is not a domain write or audit event. Missing values retain the existing in-memory defaults; do not add unrelated session writes.

### Error dispatch and the 404 current entry

The Boot `/error` dispatch has no navigation entry of its own. Exempt it from the normal exactly-one-entry rule. Preserve the original matched route pattern in a request attribute before invoking the original handler. On the error dispatch, obtain the original URI from `jakarta.servlet.error.request_uri` and the original status from `jakarta.servlet.error.status_code`; provide these as `originalRequestUri` and `originalStatus` in the `error.html` model, not as `/error` or its dispatch status. Use the preserved original pattern to mark its module entry when the request matched a known page. When the error handler returns a view and a safe shell context can be assembled, the same interceptor attaches `shell` to that error view.

For a genuine unmapped-path 404 there is no original matched pattern: render the shell, when its context can be built, with `activeEntry` and `currentModule` absent and no `aria-current` item. Do not mark the dashboard or another arbitrary entry current. `error.html` uses the shared layout when `shell` is present and a safe standalone error layout otherwise; remove its reduced `module-header` reference. If session normalization/context cannot safely produce a shell, render standalone without partial identity data. Keep exception details private. A 404 raised by a known mapped page may retain that page’s entry from the saved pattern.

### Visibility is Platform-owned

The proposed per-module `navigationEntries(Actor)` filtering is superseded by `List<NavigationEntry> navigationEntries()`: providers return their complete immutable entry metadata without actor-specific filtering. Platform applies one `NavigationVisibility` predicate using a proposed `minimumRole` on each `NavigationEntry`. With the current `Actor.Role` values, `VIEWER` minimum is visible to both roles and `ADMIN` minimum only to administrators, preserving the existing admin-only entity/persona/audit links. This is presentation filtering only: every handler and service remains authoritative, and a denied request continues to render the 403 error in the shell when context is available.

### Route and template inventory tests

The UI/Integration follow-up supplies a packaged `MockMvc` inventory test using `RequestMappingHandlerMapping` across the composed modules. Enumerate every mapping pattern and HTTP verb, including POST handlers that can return a view. Exempt `@ResponseBody`/`@RestController`, `ResponseEntity`, non-HTML `produces` mappings, `.csv` routes, and `@StandalonePrintView` handlers. For each remaining page pattern, assert exactly one live provider entry using the exact pattern comparison above.

Drive every eligible GET page route with a route-specific fixture (including valid path-variable IDs, entity, and persona) and assert that it renders the shared shell, that `shell.actor` equals the actor resolved from that session, and that exactly one navigation link is current and agrees with the matched route. Enumerate view-returning POST routes separately and exercise their validation/error re-render path without a successful business write; cover any other view-returning verb explicitly rather than assuming it is a GET. Include a mapped 403, a mapped-resource 404, an unmapped 404, stale persona/entity recovery, and a context-unavailable standalone error case.

Classpath-scan `META-INF/kitchensink/templates/**/*.html` across all module resources, not just `erp-app`. For every normal page template, assert it calls `platform/layout :: page(` and is reachable from a mapped view exercised by the inventory. Assert that no page template or `error.html` references the reduced `module-header`; only the fragment declaration itself is excluded from that reference check. Treat shared fragments/layout, the conditional `error.html`, and marker-identified standalone print templates as explicit infrastructure exceptions to the normal-page layout assertion; test the error and print paths separately.

### Sidebar provider cut-over and known deviations

Do not make the sidebar read providers until providers for every existing sidebar entry are registered. Keep the current static sidebar intact through that migration checkpoint, then switch the sidebar to the complete provider set in one cut-over. The provider-built administrator menu test must equal the current IDs `dashboard`, `crm`, `catalog`, `pricing`, `quotations`, `sales`, `storefront`, `subscriptions`, `inventory`, `procurement`, `fulfillment`, `accounting`, `reports`, `receivables`, `payables`, `treasury`, `assets`, `workforce`, `projects`, `risk`, `settings`, `entities`, `personas`, `audit`, `attachments`, and `about`, plus `manufacturing`, `quality`, `service`, and `reporting`, in the specified groups/order. Apply `minimumRole` to the viewer menu and assert that it is the same set filtered only by the Platform predicate.

Quality remains the explicit deviation until it has a real authorized GET page. Include its new sidebar ID only as a clearly labeled unavailable, non-link entry with no href and no page patterns; it is not a routable page and does not satisfy a route mapping. Once Quality supplies a page, replace that placeholder with the live href and exact patterns. The proposed entry shape therefore needs an availability state; a null href is permitted only for this unavailable placeholder, never for a live entry.

Until the icon package supplies enough distinct symbols, registration validation checks only that each icon key exists in the bundled sprite; defer distinct-icon-per-entry/group validation to that package. `PlatformService.inbox` returns at most 100 notifications, so it cannot provide an exact unread total. Require a proposed Platform-owned `unreadNotificationCount(Actor actor, long entityId)` read, authorized for that actor/entity and read-only; do not derive an exact count from the truncated list. This query is not currently available.

All corrections above remain **PROPOSED** pending the requested exact-blob UI and Integration re-reviews. They do not authorize an application implementation, change module dependencies, or make any existing route/template contract available.

## Section 2 API correction (append-only)

This addendum is part of Section 2, “Proposed API and template entry point.” It supersedes the earlier Section 2 API declarations and actor-filtering description where they conflict with the following signatures. No earlier text is changed; Section 11 remains authoritative for the runtime behavior. These contracts remain **PROPOSED** and are not an API availability claim.

```java
public interface ModuleNavigationContributor {
    List<NavigationEntry> navigationEntries();
}

public enum NavigationAvailability {
    AVAILABLE, UNAVAILABLE
}

public record NavigationEntry(
        String id,
        String moduleId,
        NavigationGroup group,
        int order,
        String label,
        String href,
        String iconKey,
        List<String> pageRoutePatterns,
        Actor.Role minimumRole,
        NavigationAvailability availability) {}

public record ShellContext(
        Actor actor,
        LocalPersona currentPersona,
        LegalEntity selectedEntity,
        List<LegalEntity> entities,
        List<LocalPersona> personaChoices,
        long unreadCount,
        String currentModule,
        NavigationEntry activeEntry,
        List<NavigationEntry> navigation,
        String selectionNotice) {}
```

`minimumRole` is `VIEWER` or `ADMIN`; providers return their complete immutable metadata without actor-specific filtering, and Platform applies the visibility predicate. An `AVAILABLE` entry must have a non-null `href` for a real, authorized GET landing route and one or more exact page-route patterns for its implemented pages. The `UNAVAILABLE` state is only for the Quality placeholder described in Section 11.9: it has a null `href` and an empty page-route-pattern list.

`ShellContext.actor` must equal the `Actor` resolved by the module controller from the same session. `selectionNotice` is `null` unless selection recovery occurs; when present, use the existing exact notice text: “The previously selected persona is no longer available; Viewer is selected.” or “The previously selected entity is no longer available; the default entity is selected.” If both selections require recovery, retain the entity-notice precedence specified in Section 11.2.