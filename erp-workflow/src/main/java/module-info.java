// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Cross-module operational workflows and atomic financial orchestration. */
module org.kitchensink.erp.workflow {
    requires java.sql;
    requires org.kitchensink.erp.accounting;
    requires org.kitchensink.erp.assets;
    requires transitive org.kitchensink.erp.catalog;
    requires transitive org.kitchensink.erp.fulfillment;
    requires org.kitchensink.erp.inventory;
    requires org.kitchensink.erp.payables;
    requires org.kitchensink.erp.platform;
    requires org.kitchensink.erp.pricing;
    requires org.kitchensink.erp.procurement;
    requires org.kitchensink.erp.quality;
    requires org.kitchensink.erp.sales;
    requires org.kitchensink.erp.storefront;
    requires transitive org.kitchensink.erp.projects;
    requires org.kitchensink.erp.workforce;
    requires org.apache.tomcat.embed.core;
    requires spring.beans;
    requires spring.boot.autoconfigure;
    requires spring.context;
    requires spring.core;
    requires spring.jdbc;
    requires spring.tx;
    requires spring.web;
    requires spring.webmvc;
    requires transitive org.kitchensink.erp.foundation;
    requires transitive org.kitchensink.erp.manufacturing;
    requires transitive org.kitchensink.erp.receivables;
    requires transitive org.kitchensink.erp.service;
    requires transitive org.kitchensink.erp.subscriptions;
    requires transitive org.kitchensink.erp.treasury;

    exports org.kitchensink.erp.workflow.api;
    opens org.kitchensink.erp.workflow.config to spring.beans, spring.context, spring.core;
    opens org.kitchensink.erp.workflow.internal to spring.beans, spring.context, spring.core;
    opens org.kitchensink.erp.workflow.web to spring.beans, spring.context, spring.core, spring.web, spring.webmvc;
}