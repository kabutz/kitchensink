// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.config;

import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.api.PlatformJobRunner;
import org.kitchensink.erp.platform.internal.JdbcPlatformService;
import org.kitchensink.erp.platform.internal.StandalonePlatformJobRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/** Wires platform operations into the composition root. */
@Configuration(proxyBeanMethods = false)
@EnableTransactionManagement
public class PlatformConfiguration {
    /** Creates platform configuration. */
    public PlatformConfiguration() {}

    /**
     * Creates the platform service.
     * @param jdbc transactional JDBC access
     * @return platform use-case service
     */
    @Bean
    public PlatformService platformService(JdbcTemplate jdbc) {
        return new JdbcPlatformService(jdbc);
    }

    /**
     * Creates the standalone monitored job runner.
     * @param platform transactional platform service
     * @return monitored job entry point
     */
    @Bean
    public PlatformJobRunner platformJobRunner(PlatformService platform) {
        return new StandalonePlatformJobRunner(platform);
    }
}
