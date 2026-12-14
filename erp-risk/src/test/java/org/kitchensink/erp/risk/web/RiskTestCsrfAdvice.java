// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.web;

import java.util.Map;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Provides inert CSRF fields to MVC-rendered test forms. */
@ControllerAdvice
public class RiskTestCsrfAdvice {
    /** Creates test-only template support. */
    public RiskTestCsrfAdvice() {}

    /** Supplies a hidden form token. */
    @ModelAttribute("_csrf")
    public Map<String, String> token() {
        return Map.of("parameterName", "_csrf", "token", "risk-test-token");
    }
}
