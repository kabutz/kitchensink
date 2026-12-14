// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import jakarta.servlet.http.HttpSession;
import java.net.URI;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.LocalPersona;
import org.kitchensink.erp.platform.api.Notification;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.stereotype.Controller;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

/** Serves the platform-owned dashboard and UI component examples. */
@Controller
public class UiController {
    private static final DateTimeFormatter AS_OF_FORMAT =
            DateTimeFormatter.ofPattern("MMM d, yyyy 'at' HH:mm z", Locale.ENGLISH);

    private final PlatformService platform;
    private final String correspondingSourceUrl;

    /**
     * Creates the UI controller.
     * @param platform public platform services for the active local persona and entity
     * @param correspondingSourceUrl URL to the source corresponding to this deployment, or blank
     */
    public UiController(PlatformService platform,
            @Value("${erp.license.corresponding-source-url:}") String correspondingSourceUrl) {
        this.platform = platform;
        if (!correspondingSourceUrl.isBlank()) {
            URI source = URI.create(correspondingSourceUrl);
            if (!("http".equalsIgnoreCase(source.getScheme()) || "https".equalsIgnoreCase(source.getScheme()))
                    || source.getHost() == null || source.getUserInfo() != null) {
                throw new IllegalArgumentException("Corresponding source URL must be an absolute HTTP(S) URL without credentials");
            }
        }
        this.correspondingSourceUrl = correspondingSourceUrl;
    }

    /**
     * Displays a dashboard using only current platform context and local notifications.
     * @param session the local persona and entity selection
     * @param model server-rendered page model
     * @return the dashboard view
     */
    @GetMapping("/dashboard")
    public String dashboard(HttpSession session, Model model) {
        ShellContext context = shellContext(session);
        addShellModel(context, model);
        model.addAttribute("timeZone", context.timeZone());
        model.addAttribute("asOf", AS_OF_FORMAT.format(ZonedDateTime.now(context.timeZone())));
        model.addAttribute("recentNotifications", context.notifications().stream().limit(5).toList());
        return "app/dashboard";
    }

    /**
     * Displays explicitly fictional examples of the reusable UI components.
     * @param session the local persona and entity selection
     * @param model server-rendered page model
     * @return the component gallery view
     */
    @GetMapping("/ui-gallery")
    public String gallery(HttpSession session, Model model) {
        addShellModel(shellContext(session), model);
        model.addAttribute("galleryFieldErrors", List.of("Example validation message"));
        return "app/ui-gallery";
    }

    /**
     * Displays local product and provenance information.
     * @param session the local persona and entity selection
     * @param model server-rendered page model
     * @return the about view
     */
    @GetMapping("/about")
    public String about(HttpSession session, Model model) {
        addShellModel(shellContext(session), model);
        model.addAttribute("correspondingSourceUrl", correspondingSourceUrl);
        return "app/about";
    }

    /**
     * Serves the complete license included in the application artifact.
     * @return the AGPL license text
     */
    @GetMapping("/license")
    @ResponseBody
    public ResponseEntity<Resource> license() {
        return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN)
                .body(new ClassPathResource("META-INF/kitchensink/LICENSE"));
    }

    private void addShellModel(ShellContext context, Model model) {
        model.addAttribute("actor", context.actor());
        model.addAttribute("currentPersona", context.currentPersona());
        model.addAttribute("selectedEntity", context.selectedEntity());
        model.addAttribute("entities", context.entities());
        model.addAttribute("personaChoices", context.personaChoices());
        model.addAttribute("unreadCount", context.unreadCount());
        model.addAttribute("shellError", context.error());
        model.addAttribute("organization", context.organization());
    }

    private ShellContext shellContext(HttpSession session) {
        String selectionError = null;
        Object selectedPersona = session.getAttribute("persona");
        Actor actor;
        try {
            actor = platform.localActor(selectedPersona instanceof String id ? id : "viewer");
        } catch (IllegalArgumentException ex) {
            session.setAttribute("persona", "viewer");
            actor = platform.localActor("viewer");
            selectionError = "The previously selected persona is no longer available; Viewer is selected.";
        }

        Object selectedEntityValue = session.getAttribute("entityId");
        long entityId = selectedEntityValue instanceof Number number ? number.longValue() : 1L;
        LegalEntity selectedEntity;
        try {
            selectedEntity = platform.legalEntity(actor, entityId);
        } catch (SecurityException ex) {
            entityId = 1L;
            session.setAttribute("entityId", entityId);
            selectedEntity = platform.legalEntity(actor, entityId);
            selectionError = "The previously selected entity is no longer available; the default entity is selected.";
        }

        var entityPage = platform.searchLegalEntities(actor, "", 0, 10);
        List<LegalEntity> entities = new ArrayList<>(entityPage.entries());
        boolean selectedEntityIncluded = false;
        for (LegalEntity entity : entities) {
            if (entity.id() == selectedEntity.id()) {
                selectedEntityIncluded = true;
                break;
            }
        }
        if (!selectedEntityIncluded) {
            entities.add(selectedEntity);
        }
        var personaPage = platform.searchSelectablePersonas("", 0, 10);
        List<LocalPersona> personaChoices = new ArrayList<>(personaPage.entries());
        String actorId = actor.id();
        if (personaChoices.stream().noneMatch(persona -> persona.id().equals(actorId))) {
            personaChoices.add(platform.selectablePersona(actorId));
        }
        LocalPersona currentPersona = platform.selectablePersona(actorId);

        ZoneId timeZone = ZoneId.of(platform.entityTimeZone(actor, entityId));
        List<Notification> notifications = platform.inbox(actor, entityId);
        long unreadCount = notifications.stream().filter(notification -> notification.readAt() == null).count();
        return new ShellContext(actor, currentPersona, selectedEntity, List.copyOf(entities),
                List.copyOf(personaChoices), timeZone, notifications, unreadCount,
                platform.organizationName(), selectionError);
    }

    private record ShellContext(Actor actor, LocalPersona currentPersona, LegalEntity selectedEntity, List<LegalEntity> entities,
                                List<LocalPersona> personaChoices, ZoneId timeZone,
                                List<Notification> notifications, long unreadCount,
                                String organization, String error) {
    }
}
