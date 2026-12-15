// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.web;

import java.util.Map;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Provides an inert form token for rendered-template assertions. */
@ControllerAdvice
public class PricingTestCsrfAdvice {
    /** Creates test-only template support. */
    public PricingTestCsrfAdvice() {}

    /** Supplies the hidden form token fields. */
    @ModelAttribute("_csrf")
    public Map<String, String> token() {
        return Map.of("parameterName", "_csrf", "token", "pricing-test-token");
    }
}
