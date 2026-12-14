// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

/** Read-state filter for a local notification inbox. */
public enum NotificationReadStatus {
    /** Include read and unread notifications. */
    ALL,
    /** Include only read notifications. */
    READ,
    /** Include only unread notifications. */
    UNREAD
}
