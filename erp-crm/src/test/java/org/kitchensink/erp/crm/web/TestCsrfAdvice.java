// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.web;

import java.util.Map;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Provides the template token shape in CRM view tests; packaged tests exercise real CSRF filters. */
@ControllerAdvice
public class TestCsrfAdvice {
    /** Creates test-only view support. */
    public TestCsrfAdvice() {}

    /**
     * Supplies the template's hidden-field values.
     * @return inert token value for rendering only
     */
    @ModelAttribute("_csrf")
    public Map<String, String> testCsrfToken() {
        return Map.of("parameterName", "_csrf", "token", "test-token");
    }
}
