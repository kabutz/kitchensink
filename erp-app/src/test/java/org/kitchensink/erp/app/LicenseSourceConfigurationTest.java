// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Checks that deployment source links cannot use unsafe or ambiguous URLs. */
class LicenseSourceConfigurationTest {
    @Test
    void acceptsBlankOrAbsoluteHttpSourceUrls() {
        assertDoesNotThrow(() -> new UiController(null, null, ""));
        assertDoesNotThrow(() -> new UiController(null, null, "https://example.org/source/revision"));
        assertDoesNotThrow(() -> new UiController(null, null, "http://localhost:8080/source"));
    }

    @Test
    void rejectsUnsupportedOrCredentialedSourceUrls() {
        for (String value : new String[] {
                "/source", "javascript:alert(1)", "https://", "https://user:pass@example.org/source"
        }) {
            assertThrows(IllegalArgumentException.class, () -> new UiController(null, null, value), value);
        }
    }
}
