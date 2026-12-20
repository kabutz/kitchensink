// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.internal;

import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.crm.config.CrmConfiguration;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.kitchensink.erp.pricing.config.PricingConfiguration;
import org.kitchensink.erp.procurement.config.ProcurementConfiguration;
import org.kitchensink.erp.procurement.web.ProcurementController;
import org.kitchensink.erp.procurement.web.TestShellContextAdvice;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Import;

/** Test composition using real Platform, CRM, Catalog, Pricing and Procurement configurations. */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import({PlatformConfiguration.class, CrmConfiguration.class, CatalogConfiguration.class,
        PricingConfiguration.class, ProcurementConfiguration.class, ProcurementController.class,
        TestShellContextAdvice.class})
public class ProcurementTestApplication {
    /** Creates the integration-test application configuration. */
    public ProcurementTestApplication() {}
}
