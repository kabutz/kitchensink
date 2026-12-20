// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.internal;

import java.util.List;
import jakarta.servlet.http.HttpSession;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.LocalPersona;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.ShellContext;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Supplies shell state when module-only Service MVC tests render the shared page layout. */
@ControllerAdvice
class ServiceTestShellContextAdvice {
    private static final NavigationEntry SERVICE_ENTRY = new NavigationEntry("service", "service",
            NavigationGroup.OPERATIONS, 6, "Service", "/service/tickets", "service",
            List.of("/service/tickets", "/service/tickets/{ticketId}", "/service/assets",
                    "/service/assets/{assetId}", "/service/maintenance", "/service/maintenance/{planId}",
                    "/service/rmas", "/service/rmas/{rmaId}"), Actor.Role.VIEWER, NavigationAvailability.AVAILABLE);

    /** Returns a route shell fixture matching the selected local persona and entity.
     * @param session request session used by the module's controller fixture
     * @return shell data for rendering the shared page layout
     */
    @ModelAttribute("shell")
    ShellContext shellContext(HttpSession session) {
        Object personaAttribute = session.getAttribute("persona");
        String personaId = personaAttribute instanceof String value ? value : "viewer";
        Actor.Role role = "admin".equals(personaId) ? Actor.Role.ADMIN : Actor.Role.VIEWER;
        Actor actor = new Actor(personaId, role);
        LocalPersona persona = new LocalPersona(personaId,
                role == Actor.Role.ADMIN ? "Administrator" : "Viewer", role, true);
        Object entityAttribute = session.getAttribute("entityId");
        long entityId = entityAttribute instanceof Number number ? number.longValue() : 1L;
        LegalEntity entity = new LegalEntity(entityId, "ENTITY-" + entityId, "Entity " + entityId, "EUR");
        return new ShellContext(actor, persona, entity, List.of(entity), List.of(persona), 0, "service",
                SERVICE_ENTRY, List.of(SERVICE_ENTRY), null);
    }
}