// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.config;

import java.time.Clock;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.quality.api.QualityInspectionDispositionService;
import org.kitchensink.erp.quality.api.QualityInspectionPlanService;
import org.kitchensink.erp.quality.api.QualityRecallEvidenceProvider;
import org.kitchensink.erp.quality.api.QualityRecallReportService;
import org.kitchensink.erp.quality.api.QualityService;
import org.kitchensink.erp.quality.internal.JdbcQualityInspectionDispositionService;
import org.kitchensink.erp.quality.internal.JdbcQualityInspectionPlanService;
import org.kitchensink.erp.quality.internal.JdbcQualityRecallReportService;
import org.kitchensink.erp.quality.internal.JdbcQualityService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/** Wires persisted Quality history and receipt inspection to owner APIs and local JDBC. */
@Configuration(proxyBeanMethods = false)
@EnableTransactionManagement
public class QualityConfiguration {
    /** Creates the Quality service configuration. */
    public QualityConfiguration() {}

    /** Registers the unavailable Quality placeholder until its first authorized page exists.
     * @return the non-link Quality navigation entry
     */
    @Bean
    public ModuleNavigationContributor qualityNavigationContributor() {
        return () -> List.of(new NavigationEntry("quality", "quality", NavigationGroup.OPERATIONS, 5,
                "Quality", null, "quality", List.of(), Actor.Role.VIEWER, NavigationAvailability.UNAVAILABLE));
    }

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

    /** Registers persisted recall reports; source collection fails closed until an owner provider is installed.
     * @param jdbc transactional Quality persistence
     * @param platform entity authorization and shared audit
     * @param providers optional future Workflow implementation of the Quality-owned evidence port
     * @param clocks optional deterministic event clock
     * @return immutable report creation and read operations
     */
    @Bean
    public QualityRecallReportService qualityRecallReportService(JdbcTemplate jdbc, PlatformService platform,
            ObjectProvider<QualityRecallEvidenceProvider> providers, ObjectProvider<Clock> clocks) {
        return new JdbcQualityRecallReportService(jdbc, platform, providers, clocks.getIfAvailable(Clock::systemUTC));
    }

    /**
     * Creates finding-only receipt inspection plans and cumulative results.
     * @param jdbc transactional Quality persistence
     * @param platform entity authorization and shared audit
     * @param inventory public receipt snapshots; Inventory remains the stock owner
     * @param clocks optional deterministic event clock
     * @return receipt-line inspection plan and result commands/queries
     */
    @Bean
    public QualityInspectionPlanService qualityInspectionPlanService(JdbcTemplate jdbc, PlatformService platform,
                                                                     InventoryService inventory,
                                                                     ObjectProvider<Clock> clocks) {
        return new JdbcQualityInspectionPlanService(jdbc, platform, inventory,
                clocks.getIfAvailable(Clock::systemUTC));
    }

    /**
     * Creates Quality quarantine/release decisions that drive Inventory-owned holds.
     * @param jdbc transactional Quality persistence
     * @param platform entity authorization and shared audit
     * @param inventory public hold/release API; Inventory remains the stock owner
     * @param plans inspection plans and findings
     * @param clocks optional deterministic event clock
     * @return disposition commands and queries
     */
    @Bean
    public QualityInspectionDispositionService qualityInspectionDispositionService(
            JdbcTemplate jdbc, PlatformService platform, InventoryService inventory,
            QualityInspectionPlanService plans, ObjectProvider<Clock> clocks) {
        return new JdbcQualityInspectionDispositionService(jdbc, platform, inventory, plans,
                clocks.getIfAvailable(Clock::systemUTC));
    }
}
