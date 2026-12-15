// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.config;

import java.time.Clock;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.quality.api.QualityService;
import org.kitchensink.erp.quality.internal.JdbcQualityService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/** Wires persisted Quality history to JDBC and shared entity/audit contracts. */
@Configuration(proxyBeanMethods = false)
@EnableTransactionManagement
public class QualityConfiguration {
    /** Creates the Quality service configuration. */
    public QualityConfiguration() {}

    /**
     * Creates the entity-scoped Quality service.
     * @param jdbc transactional JDBC access to the application database
     * @param platform shared entity authorization and audit contract
     * @param procurement public same-entity supplier identity query
     * @param clocks optional application clock for deterministic business timestamps
     * @return Quality record and history operations
     */
    @Bean
    public QualityService qualityService(JdbcTemplate jdbc, PlatformService platform, ProcurementService procurement,
                                         ObjectProvider<Clock> clocks) {
        return new JdbcQualityService(jdbc, platform, procurement, clocks.getIfAvailable(Clock::systemUTC));
    }
}