// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Read-only financial, operational, and sales reports composed from public owner-module APIs. */
module org.kitchensink.erp.reporting {
    requires transitive org.kitchensink.erp.foundation;
    requires transitive org.kitchensink.erp.platform;
    requires transitive org.kitchensink.erp.accounting;
    requires org.kitchensink.erp.inventory;
    requires transitive org.kitchensink.erp.risk;
    requires transitive org.kitchensink.erp.projects;
    requires transitive org.kitchensink.erp.procurement;
    requires transitive org.kitchensink.erp.payables;
    requires org.kitchensink.erp.quotations;
    requires org.kitchensink.erp.sales;
    requires org.kitchensink.erp.receivables;
    requires org.kitchensink.erp.fulfillment;
    requires org.kitchensink.erp.workforce;
    requires org.kitchensink.erp.service;
    requires org.kitchensink.erp.manufacturing;
    requires transitive org.kitchensink.erp.quality;
    requires org.kitchensink.erp.subscriptions;
    requires org.kitchensink.erp.workflow;
    requires spring.boot.autoconfigure;
    requires spring.beans;
    requires spring.context;
    requires spring.core;
    requires spring.tx;
    requires spring.web;
    requires spring.webmvc;
    requires org.apache.tomcat.embed.core;

    exports org.kitchensink.erp.reporting.api;
    opens org.kitchensink.erp.reporting.internal to spring.beans, spring.boot.autoconfigure,
            spring.context, spring.core;
    opens org.kitchensink.erp.reporting.web to spring.beans, spring.context, spring.core,
            spring.web, spring.webmvc;
}