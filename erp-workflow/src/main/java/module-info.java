// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Cross-module operational workflows and atomic financial orchestration. */
module org.kitchensink.erp.workflow {
    requires transitive org.kitchensink.erp.foundation;
    requires org.kitchensink.erp.platform;
    requires org.kitchensink.erp.fulfillment;
    requires org.kitchensink.erp.accounting;
    requires org.kitchensink.erp.pricing;
    requires transitive org.kitchensink.erp.receivables;
    requires transitive org.kitchensink.erp.service;
    requires org.kitchensink.erp.payables;
    requires transitive org.kitchensink.erp.treasury;
    requires org.kitchensink.erp.workforce;
    requires spring.beans;
    requires spring.context;
    requires spring.core;
    requires spring.jdbc;
    requires spring.tx;
    requires spring.boot.autoconfigure;
    requires java.sql;

    exports org.kitchensink.erp.workflow.api;
    opens org.kitchensink.erp.workflow.config to spring.beans, spring.context, spring.core;
    opens org.kitchensink.erp.workflow.internal to spring.beans, spring.context, spring.core;
}