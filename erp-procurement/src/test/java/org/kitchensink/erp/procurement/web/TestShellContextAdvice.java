// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.LocalPersona;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.api.ShellContext;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Supplies shell context to procurement module tests that render templates outside the app composition. */
@ControllerAdvice
public final class TestShellContextAdvice {
    private final PlatformService platform;

    /** Creates the test shell model provider.
     * @param platform local persona and entity operations
     */
    public TestShellContextAdvice(PlatformService platform) {
        this.platform = platform;
    }

    /** Creates the shell model from the same local persona and entity selections used by page tests.
     * @param request current test request
     * @return the minimum complete shell model needed by the shared layout
     */
    @ModelAttribute("shell")
    public ShellContext shellContext(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Object selectedPersona = session == null ? null : session.getAttribute("persona");
        String personaId = selectedPersona instanceof String id ? id : "viewer";
        Actor actor;
        try {
            actor = platform.localActor(personaId);
        } catch (IllegalArgumentException ex) {
            actor = platform.localActor("viewer");
        }

        Object selectedEntityValue = session == null ? null : session.getAttribute("entityId");
        long entityId = selectedEntityValue instanceof Number number ? number.longValue() : 1L;
        LegalEntity selectedEntity;
        try {
            selectedEntity = platform.legalEntity(actor, entityId);
        } catch (IllegalArgumentException | SecurityException ex) {
            selectedEntity = platform.legalEntity(actor, 1L);
        }

        LocalPersona currentPersona = platform.selectablePersona(actor.id());
        return new ShellContext(actor, currentPersona, selectedEntity, List.of(selectedEntity),
                List.of(currentPersona), 0, null, null, List.of(), null);
    }
}