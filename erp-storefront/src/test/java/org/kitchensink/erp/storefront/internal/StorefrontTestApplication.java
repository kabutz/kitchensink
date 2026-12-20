// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.internal;

import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.crm.config.CrmConfiguration;
import org.kitchensink.erp.inventory.config.InventoryConfiguration;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.kitchensink.erp.pricing.config.PricingConfiguration;
import org.kitchensink.erp.storefront.config.StorefrontConfiguration;
import org.kitchensink.erp.storefront.web.StorefrontTestShellContextAdvice;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Import;

/** Test composition using the actual public module configurations. */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import({PlatformConfiguration.class, CrmConfiguration.class, CatalogConfiguration.class,
        PricingConfiguration.class, InventoryConfiguration.class, StorefrontConfiguration.class,
        StorefrontTestShellContextAdvice.class})
public class StorefrontTestApplication {
    /** Creates the integration-test application configuration. */
    public StorefrontTestApplication() {}
}
