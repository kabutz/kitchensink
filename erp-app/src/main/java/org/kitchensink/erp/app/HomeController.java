// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.ui.Model;
import jakarta.servlet.http.HttpSession;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;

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
        if (actor.role() == Actor.Role.ADMIN) {
            model.addAttribute("audit", platform.audit(actor));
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
