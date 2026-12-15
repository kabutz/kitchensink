// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Customer invoices, credits, debits, write-offs, payments, dunning, aging and collections. */
module org.kitchensink.erp.receivables {
    requires transitive org.kitchensink.erp.foundation;
    requires org.kitchensink.erp.platform;
    requires org.kitchensink.erp.crm;
    requires org.kitchensink.erp.catalog;
    requires org.kitchensink.erp.pricing;
    requires org.kitchensink.erp.accounting;
    requires org.kitchensink.erp.sales;
    requires org.kitchensink.erp.fulfillment;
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

    exports org.kitchensink.erp.receivables.api;
    exports org.kitchensink.erp.receivables.config;
    opens org.kitchensink.erp.receivables.internal to spring.core, spring.beans, spring.context;
    opens org.kitchensink.erp.receivables.web to spring.core, spring.beans, spring.context,
            spring.expression, spring.web, spring.webmvc;
}
