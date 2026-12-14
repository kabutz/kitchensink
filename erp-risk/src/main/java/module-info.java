// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Risk register, credit exposure, concentration, scoring and stress scenarios. */
module org.kitchensink.erp.risk {
    requires transitive org.kitchensink.erp.foundation;
    requires org.kitchensink.erp.platform;
    requires org.kitchensink.erp.crm;
    requires org.kitchensink.erp.accounting;
    requires org.kitchensink.erp.inventory;
    requires org.kitchensink.erp.procurement;
    requires org.kitchensink.erp.sales;
    requires org.kitchensink.erp.receivables;
    requires org.kitchensink.erp.payables;
    requires org.kitchensink.erp.treasury;
    requires org.kitchensink.erp.pricing;
    requires spring.context;
    requires spring.beans;
    requires spring.core;
    requires spring.expression;
    requires spring.jdbc;
    requires spring.tx;
    requires spring.web;
    requires spring.webmvc;
    requires org.apache.tomcat.embed.core;
    requires java.sql;

    exports org.kitchensink.erp.risk.api;
    exports org.kitchensink.erp.risk.config;
    opens org.kitchensink.erp.risk.internal to spring.core, spring.beans, spring.context;
    opens org.kitchensink.erp.risk.web to spring.core, spring.beans, spring.context,
            spring.expression, spring.web, spring.webmvc;
}
