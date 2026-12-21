// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.internal;

import org.kitchensink.erp.crm.config.CrmConfiguration;
import org.kitchensink.erp.crm.web.CrmTestShellContextAdvice;
import org.kitchensink.erp.crm.web.TestCsrfAdvice;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Import;

/** Test composition root using the actual platform and CRM configurations. */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import({PlatformConfiguration.class, CrmConfiguration.class, TestCsrfAdvice.class,
        CrmTestShellContextAdvice.class})
public class CrmTestApplication {
    /** Creates the test application configuration. */
    public CrmTestApplication() {}
}
