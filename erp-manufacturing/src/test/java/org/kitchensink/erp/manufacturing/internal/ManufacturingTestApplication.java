// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.internal;

import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.manufacturing.config.ManufacturingConfiguration;
import org.kitchensink.erp.manufacturing.web.BomRevisionController;
import org.kitchensink.erp.manufacturing.web.ManufacturingController;
import org.kitchensink.erp.manufacturing.web.SchedulingController;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Import;

/** Test composition using the actual manufacturing, catalog and platform module configurations. */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import({PlatformConfiguration.class, CatalogConfiguration.class, ManufacturingConfiguration.class,
        ManufacturingController.class, BomRevisionController.class, SchedulingController.class})
public class ManufacturingTestApplication {
    /** Creates the integration-test application configuration. */
    public ManufacturingTestApplication() {}
}
