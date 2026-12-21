// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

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

/** Supplies shell context when the module-only demo-data MVC tests render shared pages. */
@ControllerAdvice
public final class DemoDataTestShellContextAdvice {
    private final PlatformService platform;

    /** Creates the test shell model provider.
     * @param platform local persona and entity operations
     */
    public DemoDataTestShellContextAdvice(PlatformService platform) {
        this.platform = platform;
    }

    /** Builds a shell model for the local selections used in module page tests.
     * @param request current MVC test request
     * @return test shell context for the selected local persona and entity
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