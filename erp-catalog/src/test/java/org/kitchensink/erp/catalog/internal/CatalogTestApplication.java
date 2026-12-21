// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.catalog.internal;

import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.catalog.web.CatalogTestShellContextAdvice;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Import;

/** Test composition using the actual catalog and platform module configurations. */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import({PlatformConfiguration.class, CatalogConfiguration.class, CatalogTestShellContextAdvice.class})
public class CatalogTestApplication {
    /** Creates the integration-test application configuration. */
    public CatalogTestApplication() {}
}
