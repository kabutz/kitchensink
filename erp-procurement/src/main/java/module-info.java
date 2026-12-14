// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Entity-scoped supplier sourcing and purchase-order workflows. */
module org.kitchensink.erp.procurement {
    requires transitive org.kitchensink.erp.foundation;
    requires org.kitchensink.erp.platform;
    requires org.kitchensink.erp.crm;
    requires org.kitchensink.erp.catalog;
    requires org.kitchensink.erp.pricing;
    requires org.kitchensink.erp.inventory;
    requires spring.context;
    requires spring.beans;
    requires spring.core;
    requires spring.jdbc;
    requires spring.tx;
    requires spring.web;
    requires spring.webmvc;
    requires org.apache.tomcat.embed.core;
    requires java.sql;

    exports org.kitchensink.erp.procurement.api;
    exports org.kitchensink.erp.procurement.config;
    opens org.kitchensink.erp.procurement.internal to spring.core, spring.beans, spring.context;
    opens org.kitchensink.erp.procurement.web to spring.core, spring.beans, spring.context, spring.web, spring.webmvc;
}
