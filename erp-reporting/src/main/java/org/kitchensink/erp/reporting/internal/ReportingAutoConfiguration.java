// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.kitchensink.erp.reporting.web.ReportingController;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/** Internal Spring composition for the reporting query and its read-only routes. */
@AutoConfiguration
@Import(ReportingController.class)
public class ReportingAutoConfiguration {
    /** Creates the read-only reporting service.
     * @param platform entity authorization and metadata
     * @param accounting financial owner queries
     * @param risk inventory owner queries
     * @param projects project owner queries
     * @return the public Reporting service contract
     */
    @Bean
    public ReportingService reportingService(PlatformService platform, AccountingService accounting,
                                             RiskService risk, ProjectsService projects) {
        return new ReportingServiceImpl(platform, accounting, risk, projects);
    }
}