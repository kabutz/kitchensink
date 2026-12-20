// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.ArrayList;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.LocalPersona;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationRegistry;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.api.ShellContext;
import org.springframework.stereotype.Component;

/** Resolves the local session context and assembles the shared shell for one registered page route. */
@Component
public final class ShellContextAssembler {
    static final String SELECTION_ATTRIBUTE = ShellContextAssembler.class.getName() + ".selection";

    private final PlatformService platform;
    private final NavigationRegistry navigation;

    /** Creates the shell assembler from the public Platform service and module navigation contributions.
     * @param platform local persona, entity and notification operations
     * @param contributors complete module navigation metadata
     */
    public ShellContextAssembler(PlatformService platform, List<ModuleNavigationContributor> contributors) {
        this.platform = platform;
        this.navigation = new NavigationRegistry(contributors);
    }

    /** Returns the exact registered MVC patterns on which the shell interceptor should run.
     * @return immutable patterns from the validated navigation registry
     */
    public List<String> registeredPageRoutePatterns() {
        return navigation.navigationEntries(new Actor("admin", Actor.Role.ADMIN)).stream()
                .flatMap(entry -> entry.pageRoutePatterns().stream())
                .distinct()
                .toList();
    }

    /** Repairs stale local selections before a controller resolves its actor and entity.
     * @param request current MVC request
     */
    void prepare(HttpServletRequest request) {
        if (request.getAttribute(SELECTION_ATTRIBUTE) == null) {
            request.setAttribute(SELECTION_ATTRIBUTE, resolveSelection(request.getSession()));
        }
    }

    /** Builds the shell using the exact registered MVC route pattern.
     * @param request current MVC request containing the normalized selection
     * @param routePattern exact MVC route pattern, or null for an unmapped error dispatch
     * @param allowUnmatched whether a missing pattern is valid for this error dispatch
     * @return the complete, actor-scoped shell model
     * @throws IllegalStateException when a normal page has no registered navigation entry
     */
    ShellContext assemble(HttpServletRequest request, String routePattern, boolean allowUnmatched) {
        prepare(request);
        Selection selection = (Selection) request.getAttribute(SELECTION_ATTRIBUTE);
        List<NavigationEntry> visibleNavigation = navigation.navigationEntries(selection.actor());
        NavigationEntry activeEntry = null;
        if (routePattern == null) {
            if (!allowUnmatched) {
                throw new IllegalStateException("A normal page must have an exact MVC route pattern.");
            }
        } else {
            NavigationEntry registeredEntry = navigation.entryForPageRoute(routePattern)
                    .orElseThrow(() -> new IllegalStateException(
                            "No navigation entry owns normal page route " + routePattern + "."));
            activeEntry = visibleNavigation.stream()
                    .filter(entry -> entry.id().equals(registeredEntry.id()))
                    .findFirst()
                    .orElse(null);
        }

        var entityPage = platform.searchLegalEntities(selection.actor(), "", 0, 10);
        List<LegalEntity> entities = new ArrayList<>(entityPage.entries());
        if (entities.stream().noneMatch(entity -> entity.id() == selection.selectedEntity().id())) {
            entities.add(selection.selectedEntity());
        }
        var personaPage = platform.searchSelectablePersonas("", 0, 10);
        List<LocalPersona> personaChoices = new ArrayList<>(personaPage.entries());
        String actorId = selection.actor().id();
        if (personaChoices.stream().noneMatch(persona -> persona.id().equals(actorId))) {
            personaChoices.add(platform.selectablePersona(actorId));
        }

        return new ShellContext(selection.actor(), platform.selectablePersona(actorId), selection.selectedEntity(),
                List.copyOf(entities), List.copyOf(personaChoices),
                platform.unreadNotificationCount(selection.actor(), selection.selectedEntity().id()),
                activeEntry == null ? null : activeEntry.moduleId(), activeEntry, visibleNavigation,
                selection.selectionNotice());
    }

    private Selection resolveSelection(HttpSession session) {
        String selectionNotice = null;
        Object selectedPersona = session.getAttribute("persona");
        String personaId = selectedPersona instanceof String id ? id : "viewer";
        Actor actor;
        try {
            actor = platform.localActor(personaId);
        } catch (IllegalArgumentException ex) {
            session.setAttribute("persona", "viewer");
            actor = platform.localActor("viewer");
            selectionNotice = "The previously selected persona is no longer available; Viewer is selected.";
        }

        Object selectedEntityValue = session.getAttribute("entityId");
        long entityId = selectedEntityValue instanceof Number number ? number.longValue() : 1L;
        LegalEntity selectedEntity;
        try {
            selectedEntity = platform.legalEntity(actor, entityId);
        } catch (IllegalArgumentException | SecurityException ex) {
            entityId = 1L;
            session.setAttribute("entityId", entityId);
            selectedEntity = platform.legalEntity(actor, entityId);
            selectionNotice = "The previously selected entity is no longer available; the default entity is selected.";
        }
        return new Selection(actor, selectedEntity, selectionNotice);
    }

    private record Selection(Actor actor, LegalEntity selectedEntity, String selectionNotice) {}
}