// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.LocalPersona;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.api.ShellContext;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Provides test shell context and inert CSRF fields to MVC-rendered views and forms. */
@ControllerAdvice
public class ReceivablesTestCsrfAdvice {
    private final PlatformService platform;

    /** Creates test-only template support. */
    public ReceivablesTestCsrfAdvice(PlatformService platform) {
        this.platform = platform;
    }

    /** Supplies a module page shell for isolated receivables MVC tests.
     * @param request current mock request
     * @return test shell context for the selected local persona and entity
     */
    @ModelAttribute("shell")
    public ShellContext shell(HttpServletRequest request) {
        Object personaAttribute = request.getSession().getAttribute("persona");
        String personaId = personaAttribute instanceof String id ? id : "viewer";
        Actor actor;
        try {
            actor = platform.localActor(personaId);
        } catch (IllegalArgumentException ex) {
            actor = platform.localActor("viewer");
        }
        Object entityAttribute = request.getSession().getAttribute("entityId");
        long entityId = entityAttribute instanceof Number number ? number.longValue() : 1L;
        LegalEntity entity;
        try {
            entity = platform.legalEntity(actor, entityId);
        } catch (IllegalArgumentException | SecurityException ex) {
            entity = platform.legalEntity(actor, 1L);
        }
        LocalPersona persona = platform.selectablePersona(actor.id());
        NavigationEntry activeEntry = new NavigationEntry("receivables", "receivables", NavigationGroup.FINANCE,
                0, "Accounts Receivable", "/receivables", "finance", List.of("/receivables"),
                Actor.Role.VIEWER, NavigationAvailability.AVAILABLE);
        return new ShellContext(actor, persona, entity, List.of(entity), List.of(persona),
                platform.unreadNotificationCount(actor, entity.id()), "receivables", activeEntry,
                List.of(activeEntry), null);
    }

    /** Supplies a hidden form token. */
    @ModelAttribute("_csrf")
    public Map<String, String> token() {
        return Map.of("parameterName", "_csrf", "token", "receivables-test-token");
    }
}
