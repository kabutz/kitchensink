// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/**
 * Composition root for the KitchenSink educational application.
 */
module org.kitchensink.erp.app {
    requires org.kitchensink.erp.demodata;
    requires spring.boot;
    requires spring.boot.autoconfigure;
    requires spring.beans;
    requires spring.context;
    requires spring.expression;
    requires spring.core;
    requires spring.web;
    requires spring.webmvc;
    requires spring.security.config;
    requires spring.security.web;
    requires org.apache.tomcat.embed.core;
    requires org.kitchensink.erp.foundation;
    requires org.kitchensink.erp.platform;
    requires org.kitchensink.erp.crm;
    requires org.kitchensink.erp.catalog;
    requires org.kitchensink.erp.manufacturing;
    requires org.kitchensink.erp.quality;
    requires org.kitchensink.erp.pricing;
    requires org.kitchensink.erp.projects;
    requires org.kitchensink.erp.accounting;
    requires org.kitchensink.erp.reporting;
    requires org.kitchensink.erp.workforce;
    requires org.kitchensink.erp.assets;
    requires org.kitchensink.erp.inventory;
    requires org.kitchensink.erp.procurement;
    requires org.kitchensink.erp.quotations;
    requires org.kitchensink.erp.sales;
    requires org.kitchensink.erp.fulfillment;
    requires org.kitchensink.erp.workflow;
    requires org.kitchensink.erp.service;
    requires org.kitchensink.erp.subscriptions;
    requires org.kitchensink.erp.receivables;
    requires org.kitchensink.erp.payables;
    requires org.kitchensink.erp.treasury;
    requires org.kitchensink.erp.risk;
    requires org.kitchensink.erp.storefront;

    opens org.kitchensink.erp.app to spring.core, spring.beans, spring.context, spring.expression, spring.web;
}
