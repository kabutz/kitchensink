// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.web;
import jakarta.servlet.http.HttpSession;
import java.time.LocalDate;
import org.kitchensink.erp.demodata.api.*;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
/** Explicit administrator onboarding; ordinary application startup never seeds. */
@Controller
public class DemoDataController {
    private final DemoDataService demo;
    private final PlatformService platform;
    /** Captures the public seed and local session contracts. */
    public DemoDataController(DemoDataService demo, PlatformService platform) {
        this.demo = demo; this.platform = platform;
    }
    /** Displays the actual completed manifest and discoverable scenario fixtures. */
    @GetMapping("/demo-data")
    public String home(HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            model.addAttribute("run", demo.current(actor).orElse(null));
            model.addAttribute("progress", demo.progress(actor));
            model.addAttribute("defaultEndDate", demo.defaultEndDate());
            return "demodata/index";
        } catch (SecurityException ex) { throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage()); }
    }
    /** Loads the explicitly selected profile using a CSRF-protected POST and redirects after success. */
    @PostMapping("/demo-data")
    public String seed(@RequestParam DemoProfile profile, @RequestParam(required = false) LocalDate endDate,
                       HttpSession session, RedirectAttributes redirect) {
        try {
            Actor actor = actor(session);
            demo.seed(actor, profile, endDate == null ? demo.defaultEndDate() : endDate);
            redirect.addFlashAttribute("message", "Fictional demo data is ready. Select a DEMO entity in the entity switcher.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        } catch (SecurityException ex) { throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage()); }
        return "redirect:/demo-data";
    }
    /** Resolves a registered persona, retaining the application's viewer default. */
    private Actor actor(HttpSession session) {
        Object persona = session.getAttribute("persona");
        return platform.localActor(persona instanceof String value ? value : "viewer");
    }
}
