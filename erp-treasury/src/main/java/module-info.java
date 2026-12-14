// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Simulated bank accounts, CSV statement import, reconciliation and cash forecast. */
module org.kitchensink.erp.treasury {
    requires transitive org.kitchensink.erp.foundation;
    requires org.kitchensink.erp.platform;
    requires org.kitchensink.erp.accounting;
    requires org.kitchensink.erp.receivables;
    requires org.kitchensink.erp.payables;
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

    exports org.kitchensink.erp.treasury.api;
    exports org.kitchensink.erp.treasury.config;
    opens org.kitchensink.erp.treasury.internal to spring.core, spring.beans, spring.context;
    opens org.kitchensink.erp.treasury.web to spring.core, spring.beans, spring.context,
            spring.expression, spring.web, spring.webmvc;
}
