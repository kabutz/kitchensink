// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.ui.Model;
import jakarta.servlet.http.HttpSession;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import java.time.LocalDate;
import java.time.ZoneId;
import java.io.IOException;

/**
 * Serves the local application's landing page.
 */
@Controller
public class HomeController {
    private final PlatformService platform;

    /**
     * Constructs the controller.
     * @param platform public platform use cases
     */
    public HomeController(PlatformService platform) {
        this.platform = platform;
    }

    /**
     * Selects the landing-page template.
     *
     * @param session local demo session
     * @param model view model
     * @return the template name
     */
    @GetMapping("/")
    public String home(HttpSession session, Model model) {
        Actor actor = actor(session);
        model.addAttribute("actor", actor);
        model.addAttribute("organization", platform.organizationName());
        model.addAttribute("entities", platform.legalEntities(actor));
        long entityId = selectedEntityId(session);
        try {
            model.addAttribute("selectedEntity", platform.legalEntity(actor, entityId));
        } catch (SecurityException ex) {
            session.setAttribute("entityId", 1L);
            entityId = 1L;
            model.addAttribute("selectedEntity", platform.legalEntity(actor, entityId));
            model.addAttribute("error", "The previously selected entity is no longer available; the default entity is selected.");
        }
        model.addAttribute("timeZone", ZoneId.of(platform.entityTimeZone(actor, entityId)));
        model.addAttribute("locations", platform.locations(actor, entityId));
        model.addAttribute("units", platform.organizationUnits(actor, entityId));
        model.addAttribute("inbox", platform.inbox(actor, entityId));
        model.addAttribute("fiscalPeriods", platform.fiscalPeriods(actor, entityId));
        if (actor.role() == Actor.Role.ADMIN) {
            model.addAttribute("audit", platform.searchAudit(actor, "", 0, 10).entries());
            model.addAttribute("numberSeries", platform.numberSeries(actor, entityId));
            model.addAttribute("viewerAccess", platform.viewerHasEntityAccess(actor, entityId));
        }

        return "app/home";
    }

    /**
     * Reports availability after checking the platform's database connection.
     * @return the local health status
     */
    @GetMapping(value = "/health", produces = "text/plain")
    @ResponseBody
    public String health() {
        platform.organizationName();
        return "UP";
    }

    /**
     * Searches the administrator-only audit trail.
     * @param text literal description filter
     * @param page zero-based page number
     * @param session local demo session
     * @param model view model
     * @return audit search template
     */
    @GetMapping("/audit")
    public String audit(@RequestParam(defaultValue = "") String text,
                        @RequestParam(defaultValue = "0") int page,
                        HttpSession session, Model model) {
        try {
            model.addAttribute("result", platform.searchAudit(actor(session), text, page, 10));
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
        model.addAttribute("text", text);
        model.addAttribute("page", page);
        return "app/audit";
    }

    /**
     * Searches notifications belonging to the selected persona and entity.
     * @param text literal message filter
     * @param page zero-based page number
     * @param session local demo session
     * @param model view model
     * @return notification search template
     */
    @GetMapping("/notifications")
    public String notifications(@RequestParam(defaultValue = "") String text,
                                @RequestParam(defaultValue = "0") int page,
                                HttpSession session, Model model) {
        try {
            model.addAttribute("result", platform.searchNotifications(actor(session), selectedEntityId(session), text, page, 10));
            model.addAttribute("timeZone", ZoneId.of(platform.entityTimeZone(actor(session), selectedEntityId(session))));
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
        model.addAttribute("text", text);
        model.addAttribute("page", page);
        return "app/notifications";
    }

    /**
     * Lists configuration snapshot runs for the selected entity.
     * @param page zero-based page number
     * @param session local demo session
     * @param model view model
     * @return job history template
     */
    @GetMapping("/jobs")
    public String jobs(@RequestParam(defaultValue = "0") int page, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = selectedEntityId(session);
            model.addAttribute("result", platform.configurationSnapshots(actor, entityId, page, 10));
            model.addAttribute("selectedEntity", platform.legalEntity(actor, entityId));
            model.addAttribute("timeZone", ZoneId.of(platform.entityTimeZone(actor, entityId)));
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
        model.addAttribute("page", page);
        return "app/jobs";
    }

    /**
     * Runs the configuration snapshot for the selected entity.
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to job history
     */
    @PostMapping("/jobs/configuration-snapshot")
    public String runConfigurationSnapshot(HttpSession session, RedirectAttributes redirect) {
        try {
            platform.runConfigurationSnapshot(actor(session), selectedEntityId(session));
            redirect.addFlashAttribute("message", "Configuration snapshot completed.");
            return "redirect:/jobs";
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/";
        }
    }

    /**
     * Lists local attachments for the selected entity.
     * @param text literal filename filter
     * @param page zero-based page number
     * @param session local demo session
     * @param model view model
     * @return attachment list template
     */
    @GetMapping("/attachments")
    public String attachments(@RequestParam(defaultValue = "") String text,
                              @RequestParam(defaultValue = "0") int page, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = selectedEntityId(session);
            model.addAttribute("result", platform.searchAttachments(actor, entityId, text, page, 10));
            model.addAttribute("selectedEntity", platform.legalEntity(actor, entityId));
            model.addAttribute("timeZone", ZoneId.of(platform.entityTimeZone(actor, entityId)));
            model.addAttribute("actor", actor);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
        model.addAttribute("page", page);
        model.addAttribute("text", text);
        return "app/attachments";
    }

    /**
     * Uploads a local attachment for the selected entity.
     * @param file uploaded file
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to attachment list
     * @throws IOException if the uploaded content cannot be read
     */
    @PostMapping("/attachments")
    public String uploadAttachment(@RequestParam MultipartFile file, HttpSession session, RedirectAttributes redirect)
            throws IOException {
        try {
            if (file.getSize() > 1048576) {
                throw new IllegalArgumentException("Attachment must contain 1 to 1048576 bytes.");
            }
            platform.addAttachment(actor(session), selectedEntityId(session), file.getOriginalFilename(), file.getBytes());
            redirect.addFlashAttribute("message", "Attachment uploaded.");
            return "redirect:/attachments";
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/";
        }
    }

    /**
     * Downloads an attachment from the selected entity.
     * @param id attachment identifier
     * @param session local demo session
     * @return download response
     */
    @GetMapping("/attachments/download")
    public ResponseEntity<byte[]> downloadAttachment(@RequestParam long id, HttpSession session) {
        try {
            var content = platform.attachment(actor(session), selectedEntityId(session), id);
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.attachment().filename(content.filename()).build().toString())
                    .header("X-Content-Type-Options", "nosniff")
                    .body(content.bytes());
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        }
    }

    /**
     * Archives or restores an attachment in the selected entity.
     * @param id attachment identifier
     * @param archived desired archive state
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the attachment list
     */
    @PostMapping("/attachments/archive")
    public String archiveAttachment(@RequestParam long id, @RequestParam boolean archived,
                                    HttpSession session, RedirectAttributes redirect) {
        try {
            platform.setAttachmentArchived(actor(session), selectedEntityId(session), id, archived);
            redirect.addFlashAttribute("message", "Attachment status saved.");
            return "redirect:/attachments";
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/";
        }
    }

    /**
     * Selects one of the two fixed local personas for the session.
     * @param persona submitted persona identifier
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the landing page
     */
    @PostMapping("/persona")
    public String selectPersona(@RequestParam String persona, HttpSession session, RedirectAttributes redirect) {
        if (!persona.equals("admin") && !persona.equals("viewer")) {
            redirect.addFlashAttribute("error", "Unknown persona.");
        } else {
            session.setAttribute("persona", persona);
        }
        return "redirect:/";
    }

    /**
     * Selects an existing legal entity in the current demo session.
     * @param id legal entity identifier
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/entity/select")
    public String selectEntity(@RequestParam long id, HttpSession session, RedirectAttributes redirect) {
        try {
            platform.legalEntity(actor(session), id);
            session.setAttribute("entityId", id);
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Creates a fictional legal entity as an administrator.
     * @param code unique reference
     * @param name display name
     * @param currency functional currency
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/entity")
    public String createEntity(@RequestParam String code, @RequestParam String name,
                               @RequestParam String currency, HttpSession session, RedirectAttributes redirect) {
        try {
            platform.createLegalEntity(actor(session), code, name, currency);
            redirect.addFlashAttribute("message", "Legal entity created.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Renames the selected legal entity as an administrator.
     * @param name new display name
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/entity/rename")
    public String renameEntity(@RequestParam String name, HttpSession session, RedirectAttributes redirect) {
        try {
            platform.renameLegalEntity(actor(session), selectedEntityId(session), name);
            redirect.addFlashAttribute("message", "Legal entity name saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Changes the selected entity's display time zone.
     * @param timeZone UTC or an IANA time zone ID
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/entity/time-zone")
    public String setTimeZone(@RequestParam String timeZone, HttpSession session, RedirectAttributes redirect) {
        try {
            platform.setEntityTimeZone(actor(session), selectedEntityId(session), timeZone);
            redirect.addFlashAttribute("message", "Entity time zone saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Changes viewer membership for the selected entity.
     * @param allowed desired viewer access
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/entity/viewer-access")
    public String setViewerAccess(@RequestParam boolean allowed, HttpSession session, RedirectAttributes redirect) {
        try {
            platform.setViewerEntityAccess(actor(session), selectedEntityId(session), allowed);
            redirect.addFlashAttribute("message", "Viewer entity access saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Creates an organizational unit in the selected entity.
     * @param code unit reference
     * @param name display name
     * @param parentId optional parent unit
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/units")
    public String createUnit(@RequestParam String code, @RequestParam String name,
                             @RequestParam(required = false) Long parentId,
                             HttpSession session, RedirectAttributes redirect) {
        try {
            platform.createOrganizationUnit(actor(session), selectedEntityId(session), code, name, parentId);
            redirect.addFlashAttribute("message", "Organization unit created.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Moves an organizational unit in the selected entity.
     * @param id unit identifier
     * @param parentId optional new parent
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/units/move")
    public String moveUnit(@RequestParam long id, @RequestParam(required = false) Long parentId,
                           HttpSession session, RedirectAttributes redirect) {
        try {
            platform.moveOrganizationUnit(actor(session), selectedEntityId(session), id, parentId);
            redirect.addFlashAttribute("message", "Organization unit parent saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Renames an organizational unit in the selected entity.
     * @param id unit identifier
     * @param name display name
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/units/rename")
    public String renameUnit(@RequestParam long id, @RequestParam String name,
                             HttpSession session, RedirectAttributes redirect) {
        try {
            platform.renameOrganizationUnit(actor(session), selectedEntityId(session), id, name);
            redirect.addFlashAttribute("message", "Organization unit name saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Changes the status of an organizational unit in the selected entity.
     * @param id unit identifier
     * @param active desired state
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/units/status")
    public String setUnitActive(@RequestParam long id, @RequestParam boolean active,
                                HttpSession session, RedirectAttributes redirect) {
        try {
            platform.setOrganizationUnitActive(actor(session), selectedEntityId(session), id, active);
            redirect.addFlashAttribute("message", "Organization unit status saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Creates a location owned by the selected entity.
     * @param code location reference
     * @param name display name
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/locations")
    public String createLocation(@RequestParam String code, @RequestParam String name,
                                 HttpSession session, RedirectAttributes redirect) {
        try {
            platform.createLocation(actor(session), selectedEntityId(session), code, name);
            redirect.addFlashAttribute("message", "Location created.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Renames a location in the selected entity.
     * @param id location identifier
     * @param name new display name
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/locations/rename")
    public String renameLocation(@RequestParam long id, @RequestParam String name,
                                 HttpSession session, RedirectAttributes redirect) {
        try {
            platform.renameLocation(actor(session), selectedEntityId(session), id, name);
            redirect.addFlashAttribute("message", "Location name saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Changes the active state of a location in the selected entity.
     * @param id location identifier
     * @param active desired state
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/locations/status")
    public String setLocationActive(@RequestParam long id, @RequestParam boolean active,
                                    HttpSession session, RedirectAttributes redirect) {
        try {
            platform.setLocationActive(actor(session), selectedEntityId(session), id, active);
            redirect.addFlashAttribute("message", "Location status saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Assigns a location to a unit in the selected entity.
     * @param id location identifier
     * @param unitId optional unit identifier
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/locations/unit")
    public String assignLocationUnit(@RequestParam long id, @RequestParam(required = false) Long unitId,
                                     HttpSession session, RedirectAttributes redirect) {
        try {
            platform.assignLocationUnit(actor(session), selectedEntityId(session), id, unitId);
            redirect.addFlashAttribute("message", "Location unit saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Sets the address of a location in the selected entity.
     * @param id location identifier
     * @param address address text, or empty to clear
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/locations/address")
    public String setLocationAddress(@RequestParam long id, @RequestParam String address,
                                     HttpSession session, RedirectAttributes redirect) {
        try {
            platform.setLocationAddress(actor(session), selectedEntityId(session), id, address);
            redirect.addFlashAttribute("message", "Location address saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Sends a local notification in the selected entity.
     * @param recipient local recipient
     * @param message notification text
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/notifications")
    public String sendNotification(@RequestParam String recipient, @RequestParam String message,
                                   HttpSession session, RedirectAttributes redirect) {
        try {
            platform.sendNotification(actor(session), selectedEntityId(session), recipient, message);
            redirect.addFlashAttribute("message", "Local notification sent.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Marks a notification belonging to the current session persona and entity read.
     * @param id notification identifier
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/notifications/read")
    public String readNotification(@RequestParam long id, HttpSession session, RedirectAttributes redirect) {
        try {
            platform.markNotificationRead(actor(session), selectedEntityId(session), id);
            redirect.addFlashAttribute("message", "Notification marked read.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Creates a number series in the selected entity.
     * @param code series code
     * @param prefix reference prefix
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/number-series")
    public String createNumberSeries(@RequestParam String code, @RequestParam String prefix,
                                     HttpSession session, RedirectAttributes redirect) {
        try {
            platform.createNumberSeries(actor(session), selectedEntityId(session), code, prefix);
            redirect.addFlashAttribute("message", "Number series created.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Allocates or retrieves a number using a caller-supplied retry key.
     * @param code series code
     * @param requestKey stable retry key
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/number-series/allocate")
    public String allocateNumber(@RequestParam String code, @RequestParam String requestKey,
                                 HttpSession session, RedirectAttributes redirect) {
        try {
            String reference = platform.allocateNumber(actor(session), selectedEntityId(session), code, requestKey);
            redirect.addFlashAttribute("message", "Allocated reference: " + reference);
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Creates an open fiscal period in the selected entity.
     * @param name period name
     * @param startsOn inclusive start
     * @param endsOn inclusive end
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/fiscal-period")
    public String createFiscalPeriod(@RequestParam String name, @RequestParam LocalDate startsOn,
                                     @RequestParam LocalDate endsOn, HttpSession session, RedirectAttributes redirect) {
        try {
            platform.createFiscalPeriod(actor(session), selectedEntityId(session), name, startsOn, endsOn);
            redirect.addFlashAttribute("message", "Fiscal period created.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Closes an open period in the selected entity.
     * @param id period identifier
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/fiscal-period/close")
    public String closeFiscalPeriod(@RequestParam long id, HttpSession session, RedirectAttributes redirect) {
        try {
            platform.closeFiscalPeriod(actor(session), selectedEntityId(session), id);
            redirect.addFlashAttribute("message", "Fiscal period closed.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    private long selectedEntityId(HttpSession session) {
        Object value = session.getAttribute("entityId");
        return value instanceof Long id ? id : 1L;
    }

    /**
     * Changes the organization as the session's administrator.
     * @param name requested organization name
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the landing page
     */
    @PostMapping("/organization")
    public String rename(@RequestParam String name, HttpSession session, RedirectAttributes redirect) {
        try {
            platform.rename(actor(session), name);
            redirect.addFlashAttribute("message", "Organization updated.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    private Actor actor(HttpSession session) {
        return "admin".equals(session.getAttribute("persona"))
                ? new Actor("admin", Actor.Role.ADMIN)
                : new Actor("viewer", Actor.Role.VIEWER);
    }
}
