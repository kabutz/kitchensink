// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;

/** Internal Spring composition for the public reporting query. */
@AutoConfiguration
public class ReportingAutoConfiguration {
    /** Creates the read-only dashboard service. */
    @Bean
    public ReportingService reportingService(PlatformService platform, AccountingService accounting) {
        return new ReportingServiceImpl(platform, accounting);
    }
}