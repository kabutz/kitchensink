// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Repeatable fictional master data, guided scenarios, fiscal periods and opening balances. */
module org.kitchensink.erp.demodata {
requires transitive org.kitchensink.erp.foundation;
requires org.kitchensink.erp.platform;
requires org.kitchensink.erp.accounting;
requires org.kitchensink.erp.fulfillment;
requires org.kitchensink.erp.receivables;
requires org.kitchensink.erp.storefront;
requires org.kitchensink.erp.crm;
requires org.kitchensink.erp.catalog;
requires org.kitchensink.erp.manufacturing;
requires org.kitchensink.erp.pricing;
requires org.kitchensink.erp.inventory;
requires org.kitchensink.erp.procurement;
requires org.kitchensink.erp.payables;
requires org.kitchensink.erp.treasury;
requires org.kitchensink.erp.quotations;
requires org.kitchensink.erp.sales;
requires org.kitchensink.erp.projects;
requires org.kitchensink.erp.workforce;
requires org.kitchensink.erp.risk;
requires org.kitchensink.erp.service;
requires org.kitchensink.erp.quality;
requires org.kitchensink.erp.workflow;
requires org.kitchensink.erp.assets;
requires org.kitchensink.erp.subscriptions;
requires spring.context;
requires spring.beans;
requires spring.core;
requires spring.jdbc;
requires spring.tx;
requires spring.web;
requires spring.webmvc;
requires org.apache.tomcat.embed.core;
requires java.sql;
exports org.kitchensink.erp.demodata.api;
exports org.kitchensink.erp.demodata.config;
opens org.kitchensink.erp.demodata.internal to spring.core, spring.beans, spring.context;
opens org.kitchensink.erp.demodata.web to spring.core, spring.beans, spring.context, spring.web, spring.webmvc;
}
