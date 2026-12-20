// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.kitchensink.erp.quality.api.QualityInspectionPlanService;
import org.kitchensink.erp.quality.api.QualityService;
import org.kitchensink.erp.quality.config.QualityConfiguration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies the app loads Quality's exported configuration from its named module. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=jdbc:h2:mem:quality_configuration_test;DB_CLOSE_DELAY=-1"
})
class QualityConfigurationRegistrationTest {
    @Autowired
    ApplicationContext context;

    /** The named Quality module contributes both persisted services to the application context. */
    @Test
    void qualityConfigurationLoadsInNamedModuleContext() {
        assertTrue(QualityConfiguration.class.getModule().isNamed());
        assertEquals("org.kitchensink.erp.quality", QualityConfiguration.class.getModule().getName());
        assertNotNull(context.getBean(QualityConfiguration.class));
        assertNotNull(context.getBean(QualityService.class));
        assertNotNull(context.getBean(QualityInspectionPlanService.class));
    }
}