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