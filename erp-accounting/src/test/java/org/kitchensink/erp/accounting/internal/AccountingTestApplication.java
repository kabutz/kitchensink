// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.internal;

import org.kitchensink.erp.accounting.config.AccountingConfiguration;
import org.kitchensink.erp.accounting.web.AccountingTestCsrfAdvice;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Import;

/** Test composition using the accounting and platform public configurations. */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import({PlatformConfiguration.class, AccountingConfiguration.class, AccountingTestCsrfAdvice.class})
public class AccountingTestApplication {
    /** Creates the integration-test application configuration. */
    public AccountingTestApplication() {}
}
