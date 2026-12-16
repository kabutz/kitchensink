// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import org.kitchensink.erp.accounting.config.AccountingConfiguration;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Import;

/** Test composition using the actual public Platform and Accounting services. */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import({PlatformConfiguration.class, AccountingConfiguration.class, ReportingTestSupportConfiguration.class})
public class ReportingTestApplication {
    /** Creates the reporting integration-test application. */
    public ReportingTestApplication() {}
}