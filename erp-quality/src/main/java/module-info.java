// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
/** Quality calculations, receipt findings and entity-scoped case history. */
module org.kitchensink.erp.quality {
    requires transitive org.kitchensink.erp.foundation;
    requires org.kitchensink.erp.platform;
    requires org.kitchensink.erp.inventory;
    requires org.kitchensink.erp.procurement;
    requires static org.kitchensink.erp.catalog;
    requires spring.beans;
    requires spring.context;
    requires spring.jdbc;
    requires spring.tx;
    requires java.sql;

    exports org.kitchensink.erp.quality.api;
    exports org.kitchensink.erp.quality.config;
    opens org.kitchensink.erp.quality.internal to spring.beans, spring.context, spring.core;
}