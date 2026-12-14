// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Supplier invoices, three-way matching, AP payments and aging. */
module org.kitchensink.erp.payables {
    requires transitive org.kitchensink.erp.foundation;
    requires org.kitchensink.erp.platform;
    requires org.kitchensink.erp.crm;
    requires org.kitchensink.erp.pricing;
    requires org.kitchensink.erp.accounting;
    requires org.kitchensink.erp.procurement;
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

    exports org.kitchensink.erp.payables.api;
    exports org.kitchensink.erp.payables.config;
    opens org.kitchensink.erp.payables.internal to spring.core, spring.beans, spring.context;
    opens org.kitchensink.erp.payables.web to spring.core, spring.beans, spring.context,
            spring.expression, spring.web, spring.webmvc;
}
