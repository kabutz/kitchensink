// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.kitchensink.erp.accounting.config.AccountingConfiguration;
import org.kitchensink.erp.assets.config.AssetsConfiguration;
import org.kitchensink.erp.catalog.config.CatalogConfiguration;
import org.kitchensink.erp.crm.config.CrmConfiguration;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.inventory.config.InventoryConfiguration;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.manufacturing.config.ManufacturingConfiguration;
import org.kitchensink.erp.payables.config.PayablesConfiguration;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.config.PlatformConfiguration;
import org.kitchensink.erp.pricing.config.PricingConfiguration;
import org.kitchensink.erp.procurement.config.ProcurementConfiguration;
import org.kitchensink.erp.projects.config.ProjectsConfiguration;
import org.kitchensink.erp.quality.config.QualityConfiguration;
import org.kitchensink.erp.receivables.config.ReceivablesConfiguration;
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

/** Focused composition with real Platform, Catalog, Inventory, Manufacturing and Workflow owners and fault injection. */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import({PlatformConfiguration.class, CrmConfiguration.class, CatalogConfiguration.class,
        PricingConfiguration.class, AccountingConfiguration.class, InventoryConfiguration.class,
        ServiceConfiguration.class, ReceivablesConfiguration.class, WorkforceConfiguration.class,
        ProcurementConfiguration.class, PayablesConfiguration.class, TreasuryConfiguration.class,
        SubscriptionConfiguration.class, ProjectsConfiguration.class, WorkflowConfiguration.class,
        AssetsConfiguration.class, QualityConfiguration.class,
        ManufacturingConfiguration.class})
public class ProductionRunTestApplication {
    private static final AtomicReference<String> ARMED_METHOD = new AtomicReference<>();
    private static final AtomicReference<String> ARMED_AUDIT_PREFIX = new AtomicReference<>();

    /** Creates the integration-test application configuration. */
    public ProductionRunTestApplication() {}

    /** Fails the next successful return of a Manufacturing production or Platform method after its write.
     * @param method public method name on one of those owner APIs
     */
    static void failAfter(String method) {
        ARMED_METHOD.set(method);
    }

    /** Fails the next Platform audit whose description starts with the prefix, after it was written.
     * @param prefix audit description prefix written by one participant
     */
    static void failAfterAudit(String prefix) {
        ARMED_AUDIT_PREFIX.set(prefix);
    }

    /** Disarms any pending injected failure. */
    static void clearFault() {
        ARMED_METHOD.set(null);
        ARMED_AUDIT_PREFIX.set(null);
    }

    /** Wraps owner APIs so a test can fail a participant after its effect was written.
     * @return bean post-processor that proxies the Manufacturing production and Platform owner APIs
     */
    @Bean
    public static BeanPostProcessor faultInjectingProductionOwnerApis() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (bean instanceof WorkOrderProductionService || bean instanceof PlatformService) {
                    return Proxy.newProxyInstance(bean.getClass().getClassLoader(),
                            ClassUtils.getAllInterfaces(bean), (proxy, method, args) -> {
                                Object result;
                                try {
                                    result = method.invoke(bean, args);
                                } catch (InvocationTargetException exception) {
                                    throw exception.getCause();
                                }
                                String prefix = ARMED_AUDIT_PREFIX.get();
                                if (prefix != null && method.getName().equals("recordAuditEvent")
                                        && args[args.length - 1] instanceof String description
                                        && description.startsWith(prefix)
                                        && ARMED_AUDIT_PREFIX.compareAndSet(prefix, null)) {
                                    throw new IllegalStateException("Injected failure after audit " + prefix);
                                }
                                if (ARMED_METHOD.compareAndSet(method.getName(), null)) {
                                    throw new IllegalStateException("Injected failure after " + method.getName());
                                }
                                return result;
                            });
                }
                return bean;
            }
        };
    }

    /** Supplies the primary fixed clock for Manufacturing and unqualified clock consumers.
     * @return clock fixed at the Manufacturing fixture date
     */
    @Bean
    @Primary
    @Qualifier("manufacturingClock")
    public Clock productionRunClock() {
        return Clock.fixed(Instant.parse("2030-07-01T10:00:00Z"), ZoneOffset.UTC);
    }

    /** Supplies Workforce's qualified fixed clock without adding another primary Clock bean.
     * @return clock fixed at the shared production fixture date
     */
    @Bean
    @Qualifier("workforceClock")
    public Clock productionWorkforceClock() {
        return Clock.fixed(Instant.parse("2030-07-01T10:00:00Z"), ZoneOffset.UTC);
    }

    /** Supplies the unrelated Sales API boundary.
     * @return mocked Sales API
     */
    @Bean
    @Primary
    public SalesService productionRunTestSalesService() {
        return Mockito.mock(SalesService.class);
    }

    /** Supplies the unrelated Fulfillment API boundary.
     * @return mocked Fulfillment API
     */
    @Bean
    @Primary
    public FulfillmentService productionRunTestFulfillmentService() {
        return Mockito.mock(FulfillmentService.class);
    }
}
