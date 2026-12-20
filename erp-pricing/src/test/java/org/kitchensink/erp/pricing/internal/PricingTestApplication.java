// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.internal;

import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.crm.config.CrmConfiguration;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.kitchensink.erp.pricing.config.PricingConfiguration;
import org.kitchensink.erp.pricing.web.PricingTestShellContextAdvice;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Import;

/** Test composition using the actual public module configurations. */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import({PlatformConfiguration.class, CrmConfiguration.class, CatalogConfiguration.class,
        PricingConfiguration.class, PricingTestShellContextAdvice.class})
public class PricingTestApplication {
    /** Creates the integration-test application configuration. */
    public PricingTestApplication() {}
}
