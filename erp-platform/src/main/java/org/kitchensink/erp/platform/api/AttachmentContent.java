// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

/**
 * Attachment download data with defensively copied bytes.
 * @param filename safe display filename
 * @param bytes file contents
 */
public record AttachmentContent(String filename, byte[] bytes) {
    /**
     * Copies the supplied content.
     * @param filename safe display filename
     * @param bytes file contents
     */
    public AttachmentContent {
        bytes = bytes.clone();
    }

    /**
     * Returns a copy of the content.
     * @return file contents
     */
    @Override
    public byte[] bytes() {
        return bytes.clone();
    }
}
