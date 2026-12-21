// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.config.AccountingConfiguration;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.config.AssetsConfiguration;
import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.crm.config.CrmConfiguration;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.inventory.config.InventoryConfiguration;
import org.kitchensink.erp.manufacturing.config.ManufacturingConfiguration;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.payables.config.PayablesConfiguration;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.kitchensink.erp.pricing.config.PricingConfiguration;
import org.kitchensink.erp.procurement.config.ProcurementConfiguration;
import org.kitchensink.erp.projects.config.ProjectsConfiguration;
import org.kitchensink.erp.receivables.config.ReceivablesConfiguration;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.config.ServiceConfiguration;
import org.kitchensink.erp.subscriptions.config.SubscriptionConfiguration;
import org.kitchensink.erp.treasury.config.TreasuryConfiguration;
import org.kitchensink.erp.workflow.config.WorkflowConfiguration;
import org.kitchensink.erp.workforce.config.WorkforceConfiguration;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.util.ClassUtils;

/** Real Payables, Receivables, Accounting, Assets, Platform and Workflow owners with post-write fault injection. */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import({PlatformConfiguration.class, CrmConfiguration.class, CatalogConfiguration.class,
        PricingConfiguration.class, AccountingConfiguration.class, InventoryConfiguration.class,
        ServiceConfiguration.class, ReceivablesConfiguration.class, WorkforceConfiguration.class,
        ProcurementConfiguration.class, PayablesConfiguration.class, TreasuryConfiguration.class,
        SubscriptionConfiguration.class, ProjectsConfiguration.class, WorkflowConfiguration.class,
        AssetsConfiguration.class, ManufacturingConfiguration.class})
public class FixedAssetPostingTestApplication {
    private static final AtomicReference<String> ARMED_METHOD = new AtomicReference<>();

    /** Creates the integration-test application configuration. */
    public FixedAssetPostingTestApplication() {}

    /** Fails the next successful return of a Payables, Accounting, Assets or Platform method after its write.
     * @param method public method name on one of those owner APIs
     */
    static void failAfter(String method) {
        ARMED_METHOD.set(method);
    }

    /** Disarms any pending injected failure. */
    static void clearFault() {
        ARMED_METHOD.set(null);
    }

    /** Wraps owner APIs so a test can fail a participant after its effect was written.
     * @return bean post-processor that proxies the participating owner APIs
     */
    @Bean
    public static BeanPostProcessor faultInjectingFixedAssetOwners() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (bean instanceof PayablesService || bean instanceof AccountingService
                        || bean instanceof AssetService || bean instanceof ReceivablesService
                        || bean instanceof PlatformService) {
                    return Proxy.newProxyInstance(bean.getClass().getClassLoader(),
                            ClassUtils.getAllInterfaces(bean), (proxy, method, args) -> {
                                Object result;
                                try {
                                    result = method.invoke(bean, args);
                                } catch (InvocationTargetException exception) {
                                    throw exception.getCause();
                                }
                                if (method.getName().equals(ARMED_METHOD.get())) {
                                    ARMED_METHOD.set(null);
                                    throw new IllegalStateException("Injected failure after " + method.getName());
                                }
                                return result;
                            });
                }
                return bean;
            }
        };
    }

    /** Supplies the fixed time source used by the fixed-asset job integration tests.
     * @return clock fixed in mid-2026
     */
    @Bean
    @Primary
    @Qualifier("fixedAssetDepreciationJobClock")
    public Clock fixedAssetPostingClock() {
        return Clock.fixed(Instant.parse("2026-06-15T10:00:00Z"), ZoneOffset.UTC);
    }

    /** Supplies the unrelated Sales API boundary.
     * @return mocked Sales API
     */
    @Bean
    @Primary
    public SalesService fixedAssetPostingTestSalesService() {
        return Mockito.mock(SalesService.class);
    }

    /** Supplies the unrelated Fulfillment API boundary.
     * @return mocked Fulfillment API
     */
    @Bean
    @Primary
    public FulfillmentService fixedAssetPostingTestFulfillmentService() {
        return Mockito.mock(FulfillmentService.class);
    }
}
