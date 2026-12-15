// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.catalog.web;

import java.util.Map;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Provides the hidden token shape for template rendering; real filters are tested in the distribution. */
@ControllerAdvice
public class CatalogTestCsrfAdvice {
    /** Creates test-only template support. */
    public CatalogTestCsrfAdvice() {}

    /**
     * Supplies an inert form token for rendered-template assertions.
     * @return hidden input values
     */
    @ModelAttribute("_csrf")
    public Map<String, String> token() {
        return Map.of("parameterName", "_csrf", "token", "catalog-test-token");
    }
}
