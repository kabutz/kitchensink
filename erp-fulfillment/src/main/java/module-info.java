// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Warehouse picking, packing, shipment and return inspection workflows. */
module org.kitchensink.erp.fulfillment {
    requires transitive org.kitchensink.erp.foundation;
    requires org.kitchensink.erp.platform;
    requires org.kitchensink.erp.catalog;
    requires org.kitchensink.erp.inventory;
    requires org.kitchensink.erp.sales;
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

    exports org.kitchensink.erp.fulfillment.api;
    exports org.kitchensink.erp.fulfillment.config;
    opens org.kitchensink.erp.fulfillment.internal to spring.core, spring.beans, spring.context;
    opens org.kitchensink.erp.fulfillment.web to spring.core, spring.beans, spring.context,
            spring.expression, spring.web, spring.webmvc;
}
