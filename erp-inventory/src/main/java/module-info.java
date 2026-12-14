// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Entity-scoped stock, warehouse, traceability and valuation workflows. */
module org.kitchensink.erp.inventory {
    requires transitive org.kitchensink.erp.foundation;
    requires org.kitchensink.erp.platform;
    requires org.kitchensink.erp.catalog;
    requires spring.context;
    requires spring.beans;
    requires spring.core;
    requires spring.jdbc;
    requires spring.tx;
    requires spring.web;
    requires spring.webmvc;
    requires org.apache.tomcat.embed.core;
    requires java.sql;

    exports org.kitchensink.erp.inventory.api;
    exports org.kitchensink.erp.inventory.config;
    opens org.kitchensink.erp.inventory.internal to spring.core, spring.beans, spring.context;
    opens org.kitchensink.erp.inventory.web to spring.core, spring.beans, spring.context, spring.web, spring.webmvc;
}
